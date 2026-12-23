package api;

import static org.junit.jupiter.api.Assertions.*;

import api.HotelApi.ApiFailure;
import com.google.gson.*;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;

/** The desktop client against a small local server that answers the way the real one does. */
class HotelApiTest {
    private static final String TOKEN = "aaa.bbb.ccc";
    private final Map<String, Object[]> answers = new ConcurrentHashMap<>();
    private final List<String> seen = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private HotelApi api;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/", x -> {
            String call = x.getRequestMethod() + " " + x.getRequestURI().getPath().substring("/api/v1/".length());
            seen.add(call + " | " + x.getRequestHeaders().getFirst("Authorization") + " | " + new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            Object[] a = answers.getOrDefault(call, new Object[] {404, "{}"});
            byte[] body = a[1].toString().getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders((int) a[0], body.length == 0 ? -1 : body.length);
            x.getResponseBody().write(body);
            x.close();
        });
        server.start();
        api = new HotelApi(server.getAddress().getPort());
        answer("POST auth/login", 200, "{\"accessToken\":\"" + TOKEN + "\",\"tokenType\":\"Bearer\",\"expiresIn\":900}");
        me(false);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void answer(String call, int status, String body) {
        answers.put(call, new Object[] {status, body});
    }

    private void me(boolean mustChange) {
        answer("GET auth/me", 200, "{\"subject\":\"staff:7\",\"username\":\"desk\",\"displayName\":\"Desk\",\"fullName\":\"Desk\",\"role\":\"STAFF\",\"mustChangePassword\":" + mustChange + "}");
    }

    private void signIn() throws Exception {
        api.login("", "desk", "a long password".toCharArray());
    }

    private static ApiFailure fails(org.junit.jupiter.api.function.Executable call) {
        return assertThrows(ApiFailure.class, call);
    }

    @Test
    void signsInAndForgetsThePassword() throws Exception {
        char[] password = "a long password".toCharArray();
        assertEquals("STAFF", api.login("", "desk", password).role());
        assertArrayEquals(new char[password.length], password);
        answer("GET rooms", 200, "[]");
        api.rooms(0);
        assertTrue(seen.get(seen.size() - 1).contains("Bearer " + TOKEN));
    }

    @Test
    void aWrongPasswordLeavesNoSession() {
        answer("POST auth/login", 401, "");
        assertEquals(401, fails(this::signIn).status());
        int calls = seen.size();
        assertEquals(401, fails(() -> api.rooms(0)).status());
        assertEquals(calls, seen.size(), "Nothing is sent without a session");
    }

    @Test
    void anEndedSessionSignsOut() throws Exception {
        signIn();
        answer("GET rooms", 401, "");
        assertEquals(401, fails(() -> api.rooms(0)).status());
        assertEquals(HotelApi.SessionMode.NONE, api.sessionMode());
    }

    @Test
    void aSessionPastItsTimeIsNotUsed() throws Exception {
        answer("POST auth/login", 200, "{\"accessToken\":\"" + TOKEN + "\",\"tokenType\":\"Bearer\",\"expiresIn\":1}");
        signIn();
        Thread.sleep(1100);
        int calls = seen.size();
        assertEquals(401, fails(() -> api.rooms(0)).status());
        assertEquals(calls, seen.size());
    }

    @Test
    void aTemporaryPasswordMustBeReplacedFirst() throws Exception {
        me(true);
        signIn();
        assertEquals(403, fails(() -> api.rooms(0)).status());
    }

    @Test
    void showsTheServersReasonButNeverItsInternals() throws Exception {
        signIn();
        answer("POST bookings/5/check-out", 409, "{\"status\":409,\"error\":\"Settle the bill first.\"}");
        assertEquals("Settle the bill first.", fails(() -> api.bookingAction(5, "check-out")).getMessage());
        answer("POST bookings/5/check-out", 500, "{\"error\":\"org.postgresql.util.PSQLException\"}");
        assertFalse(fails(() -> api.bookingAction(5, "check-out")).getMessage().contains("postgresql"));
        answer("POST bookings/5/check-out", 503, "");
        assertEquals(503, fails(() -> api.bookingAction(5, "check-out")).status());
        assertEquals(HotelApi.SessionMode.PRIVATE, api.sessionMode(), "A server problem does not sign anyone out");
    }

    @Test
    void aLostConnectionIsReportedNotHidden() throws Exception {
        signIn();
        server.stop(0);
        assertEquals(0, fails(() -> api.rooms(0)).status());
    }

    @Test
    void moneyIsSentAsGivenAndTheHotelDayComesBack() throws Exception {
        signIn();
        answer("POST operations/payment", 200, "{\"saved\":true,\"businessDate\":\"2026-02-03\"}");
        var payment = Map.of("bookingId", "5", "amount", "100.50", "requestId", "r-1");
        assertEquals("2026-02-03", api.operationsWrite("payment", payment));
        String sent = seen.get(seen.size() - 1);
        assertEquals(JsonParser.parseString(new Gson().toJson(payment)), JsonParser.parseString(sent.substring(sent.lastIndexOf(" | ") + 3)));
        answer("POST operations/stock", 200, "{\"saved\":true}");
        assertEquals("", api.operationsWrite("stock", Map.of()));
    }

    @Test
    void savesTheInvoiceExactlyAsTheServerMadeIt() throws Exception {
        signIn();
        byte[] pdf = "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII);
        answer("GET operations/invoice/9", 200, "{\"filename\":\"GA-1.pdf\",\"pdf\":\"" + Base64.getEncoder().encodeToString(pdf) + "\"}");
        assertArrayEquals(pdf, api.invoicePdf(9));
    }

    @Test
    void onlySafeServerAddressesAreAccepted() {
        for (String bad : List.of("http://hotel.example/api/v1/", "https://user:pass@hotel.example/", "ftp://hotel.example/", "https://hotel.example/?x=1"))
            assertThrows(IllegalArgumentException.class, () -> new HotelApi(URI.create(bad)), bad);
        assertEquals("https://hotel.example/api/v1/", new HotelApi(URI.create("https://hotel.example")).baseUri().toString());
    }

    @Test
    void aNewHotelIsOpenedOnceAndItsPasswordIsWiped() throws Exception {
        String subject = "hotel:0b0f7a52-93a4-4d8a-9a53-5f7d5e6c1a10:staff:1";
        answer("POST auth/register", 201, "{\"accessToken\":\"" + TOKEN + "\",\"tokenType\":\"Bearer\",\"expiresIn\":900}");
        answer("GET auth/me", 200, "{\"subject\":\"" + subject + "\",\"fullName\":\"Asha\",\"role\":\"ADMIN\",\"mustChangePassword\":false,\"hotelId\":\"SEAV1234\",\"hotelName\":\"Sea View\"}");
        char[] password = "a long password".toCharArray();
        var who = api.register(new HotelApi.Registration("Asha", "Sea View", "asha@example.test", null, "Goa"), password);
        assertEquals("SEAV1234", who.hotelId());
        assertArrayEquals(new char[password.length], password);
        assertEquals(1, seen.stream().filter(s -> s.startsWith("POST auth/register")).count());

        answer("POST auth/register", 409, "{\"error\":\"There is already an account with this email address. Sign in instead.\"}");
        var taken = fails(() -> api.register(new HotelApi.Registration("Asha", "Sea View", "asha@example.test", null, "Goa"), "a long password".toCharArray()));
        assertTrue(taken.getMessage().contains("already an account"));
        assertEquals(HotelApi.SessionMode.NONE, api.sessionMode());
    }

    @Test
    void theWaitForAStartingServerGrowsButStaysShort() {
        assertTrue(BackendHealth.retryDelay(1000, 1, 0) < BackendHealth.retryDelay(1000, 4, 0));
        assertTrue(BackendHealth.retryDelay(1000, 50, 1) <= 15_000);
    }

    @Test
    void demoAndRealWorkNeverMix() throws Exception {
        assertEquals("demo/bookings/5/check-in", HotelApi.resolvePath("bookings/5/check-in", HotelApi.SessionMode.DEMO));
        assertEquals("bookings", HotelApi.resolvePath("bookings", HotelApi.SessionMode.PRIVATE));
        assertEquals("demo/staff/3/active", HotelApi.resolvePath("staff/3/active", HotelApi.SessionMode.DEMO));
        fails(() -> HotelApi.resolvePath("auth/password", HotelApi.SessionMode.DEMO));
        fails(() -> HotelApi.resolvePath("demo/rooms", HotelApi.SessionMode.PRIVATE));
        assertThrows(IllegalArgumentException.class, () -> HotelApi.resolvePath("../actuator", HotelApi.SessionMode.PRIVATE));
    }
}
