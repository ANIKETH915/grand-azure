package api;

import com.google.gson.*;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Connected API client. Requires HTTPS for remote servers; permits HTTP only on loopback for local development. */
public final class HotelApi {
    public static final String PRODUCTION_API_URL = "https://grand-azure-54sl.onrender.com/api/v1/";
    public static final String DEFAULT_SAMPLE_LABEL = "Sample record \u2014 added for viewing purposes.";
    private static final Gson JSON = new Gson();
    private static final Set<String> ROLES = Set.of("ADMIN", "STAFF");
    private static final Pattern JWT_PATTERN = Pattern.compile("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");
    private static final Pattern DEMO_OPERATION_PATH = Pattern.compile("^operations/(?:[a-z-]{1,40}|invoice/[1-9]\\d*)$");
    private static final Set<String> DEMO_DIRECT_PATHS = Set.of(
            "demo/me", "demo/auth/me", "demo/samples", "demo/session", "demo/dashboard", "demo/audit"
    );
    private static final Set<String> DEMO_EXACT_HOTEL_PATHS = Set.of(
            "auth/me", "audit", "dashboard",
            "access/admin", "access/finance", "access/reception", "access/housekeeping",
            "rooms", "rooms/available", "guests", "bookings"
    );

    public enum SessionMode { NONE, PRIVATE, DEMO }

    public record DemoSession(String workspaceId, String role, Instant createdAt, Instant expiresAt) {}

    public record SampleRecords(
            String label,
            Set<Long> rooms,
            Set<Long> guests,
            Set<Long> bookings,
            Set<Long> folios,
            Set<Long> payments,
            Set<Long> invoices,
            Set<Long> services) {
        public static SampleRecords empty() {
            return new SampleRecords("", Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), Set.of());
        }

        public boolean isSample(String entityType, long id) {
            if (id <= 0 || entityType == null) return false;
            return switch (entityType) {
                case "ROOM" -> rooms.contains(id);
                case "GUEST" -> guests.contains(id);
                case "BOOKING" -> bookings.contains(id);
                case "FOLIO" -> folios.contains(id);
                case "PAYMENT" -> payments.contains(id);
                case "INVOICE" -> invoices.contains(id);
                case "SERVICE" -> services.contains(id);
                default -> false;
            };
        }

        public boolean isSample(String entityType, String idText) {
            if (idText == null || idText.isBlank()) return false;
            try {
                return isSample(entityType, Long.parseLong(idText.strip()));
            } catch (NumberFormatException ex) {
                return false;
            }
        }
    }

    public record EndDemoResult(boolean deletedOnServer, boolean alreadyExpired, String message) {}

    private final URI base;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).proxy(java.net.ProxySelector.of(null)).build();
    private final Set<CompletableFuture<HttpResponse<byte[]>>> pendingRequests = ConcurrentHashMap.newKeySet();
    private String token;
    private SessionMode mode = SessionMode.NONE;
    private boolean passwordChangeRequired;
    private Instant expiry = Instant.EPOCH;
    private DemoSession demoSession;
    private long sessionEpoch;

    /** hotelId is what the hotel's staff type to sign in; a demo has none. */
    public record Identity(String subject, String role, String fullName, boolean mustChangePassword, String hotelId, String hotelName) {}
    /** Opens a new hotel. The password goes separately so it can be wiped. */
    public record Registration(String fullName, String hotelName, String email, String phone, String location) {}
    public record RoomInput(String roomNumber, String roomType, int floor, java.math.BigDecimal price, int capacity) {}
    public record GuestInput(String fullName, String email, String phone, String address) {
        public GuestInput(String fullName, String email, String phone) { this(fullName,email,phone,null); }
    }
    public record BookingInput(long roomId, long customerId, String checkIn, String checkOut, int guestCount) {}
    public record BookingChange(String checkIn, String checkOut, int guestCount) {}
    public static final class ApiFailure extends IOException {
        private static final long serialVersionUID = 1L;
        private final int status;
        public ApiFailure(int status, String message) { super(message); this.status = status; }
        public int status() { return status; }
    }
    public HotelApi(int port) {
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Invalid backend port.");
        base = validateBaseUri(URI.create("http://127.0.0.1:" + port + "/api/v1/"));
    }
    public HotelApi(URI baseUri) {
        base = validateBaseUri(baseUri);
    }
    public static URI resolveConfiguredUri() {
        String configured = System.getProperty("grandazure.api.url");
        if (configured == null || configured.isBlank()) configured = System.getenv("GRANDAZURE_API_URL");
        if (configured != null && !configured.isBlank()) return validateBaseUri(URI.create(configured.strip()));
        String portProperty = System.getProperty("grandazure.backend.port");
        if (portProperty != null && !portProperty.isBlank()) {
            int port = Integer.parseInt(portProperty.strip());
            if (port < 1 || port > 65535) throw new IllegalArgumentException("Invalid grandazure.backend.port (1-65535).");
            return validateBaseUri(URI.create("http://127.0.0.1:" + port + "/api/v1/"));
        }
        return validateBaseUri(URI.create(PRODUCTION_API_URL));
    }
    public URI baseUri() { return base; }
    public URI healthUri() {
        try {
            return new URI(base.getScheme(), null, base.getHost(), base.getPort(), "/actuator/health/readiness", null, null);
        } catch (java.net.URISyntaxException ex) {
            throw new IllegalArgumentException("Cannot derive health URI from backend URI.", ex);
        }
    }
    public static URI validateBaseUri(URI uri) {
        if (uri == null || !uri.isAbsolute()) throw new IllegalArgumentException("Backend URI must be absolute.");
        if (uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("Backend URI must not include credentials, query, or fragment.");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(java.util.Locale.ROOT);
        String host = uri.getHost();
        if (host == null || host.isBlank()) throw new IllegalArgumentException("Backend URI requires a host.");
        if ("http".equals(scheme)) {
            if (!isLoopbackHost(host)) throw new IllegalArgumentException("Non-local HTTP backend connections are prohibited; HTTPS is required.");
        } else if (!"https".equals(scheme)) {
            throw new IllegalArgumentException("Unsupported backend URI scheme: " + scheme);
        }
        String path = uri.getRawPath();
        if (path == null || path.isEmpty() || "/".equals(path)) path = "/api/v1/";
        else if (!path.endsWith("/")) path = path + "/";
        try {
            return new URI(scheme, null, host, uri.getPort(), path, null, null).normalize();
        } catch (java.net.URISyntaxException ex) {
            throw new IllegalArgumentException("Invalid backend URI.", ex);
        }
    }
    private static boolean isLoopbackHost(String host) {
        String h = host.toLowerCase(java.util.Locale.ROOT);
        if (h.startsWith("[") && h.endsWith("]")) h = h.substring(1, h.length() - 1);
        return "localhost".equals(h) || "127.0.0.1".equals(h) || "::1".equals(h) || "0:0:0:0:0:0:0:1".equals(h);
    }

    public static String resolvePath(String rawPath, SessionMode activeMode) throws ApiFailure {
        if (rawPath == null || rawPath.isBlank() || rawPath.startsWith("/") || rawPath.contains("..") || rawPath.contains("//")) {
            throw new IllegalArgumentException("Invalid API path.");
        }
        int q = rawPath.indexOf('?');
        String path = q >= 0 ? rawPath.substring(0, q) : rawPath;
        String query = q >= 0 ? rawPath.substring(q) : "";

        if (activeMode == SessionMode.DEMO) {
            if (DEMO_DIRECT_PATHS.contains(path)) return rawPath;
            if (isSupportedHotelDemoPath(path)) return "demo/" + path + query;
            throw new ApiFailure(403, "This action is restricted or unavailable in Demo Mode.");
        }

        if ("demo".equals(path) || path.startsWith("demo/")) {
            if (activeMode == SessionMode.PRIVATE) {
                throw new ApiFailure(403, "Demo endpoints cannot be called from a private session.");
            }
            if (!"demo/session".equals(path)) {
                throw new ApiFailure(401, "Demo session is not active.");
            }
        }
        return rawPath;
    }

    private static boolean isSupportedHotelDemoPath(String path) {
        if (DEMO_EXACT_HOTEL_PATHS.contains(path)) return true;
        if (path.matches("^rooms/[1-9]\\d*(?:/status)?$")) return true;
        if (path.matches("^staff(?:/[1-9]\\d*(?:/(?:active|reset-password))?)?$")) return true;
        if (path.matches("^guests/[1-9]\\d*$")) return true;
        if (path.matches("^bookings/[1-9]\\d*(?:/(?:cancel|check-in|check-out))?$")) return true;
        return DEMO_OPERATION_PATH.matcher(path).matches();
    }

    public synchronized SessionMode sessionMode() { return mode; }
    public synchronized boolean isDemoMode() { return mode == SessionMode.DEMO; }
    public synchronized DemoSession demoSession() { return demoSession; }
    public synchronized long sessionEpoch() { return sessionEpoch; }

    public synchronized void cancelPendingRequests() {
        for (var pending : pendingRequests) pending.cancel(true);
        pendingRequests.clear();
    }

    public synchronized void logout() {
        token = null;
        mode = SessionMode.NONE;
        expiry = Instant.EPOCH;
        passwordChangeRequired = false;
        demoSession = null;
        sessionEpoch++;
        cancelPendingRequests();
    }

    /** Staff give their hotel's ID. Registered administrators leave it empty and use their email address. */
    public Identity login(String hotelId, String username, char[] password) throws IOException, InterruptedException {
        return enter("auth/login", password, secret -> Map.of("accountType", "STAFF", "hotelId", hotelId, "identifier", username, "password", secret));
    }

    /** Opens a new hotel and signs its administrator in. */
    public Identity register(Registration r, char[] password) throws IOException, InterruptedException {
        return enter("auth/register", password, secret -> {
            Map<String, String> form = new java.util.HashMap<>(Map.of("fullName", r.fullName(), "hotelName", r.hotelName(), "email", r.email(), "location", r.location(), "password", secret, "confirmPassword", secret));
            if (r.phone() != null) form.put("phone", r.phone());
            return form;
        });
    }

    private Identity enter(String path, char[] password, java.util.function.Function<String, Map<String, String>> form) throws IOException, InterruptedException {
        synchronized (this) {
            logout();
        }
        try {
            JsonObject data = request("POST", path, form.apply(new String(password)), false).getAsJsonObject();
            String received = data.get("accessToken").getAsString();
            long seconds = data.get("expiresIn").getAsLong();
            if (!"Bearer".equalsIgnoreCase(data.get("tokenType").getAsString()) || !JWT_PATTERN.matcher(received).matches() || seconds < 1 || seconds > 900)
                throw new ApiFailure(0, "Unexpected login response.");
            synchronized (this) {
                token = received;
                mode = SessionMode.PRIVATE;
                expiry = Instant.now().plusSeconds(seconds);
                demoSession = null;
                sessionEpoch++;
            }
            Identity identity = me();
            if (!ROLES.contains(identity.role()) || !identity.subject().matches("(hotel:[0-9a-f-]{36}:)?staff:[1-9][0-9]*")) throw new ApiFailure(403, "Staff account required.");
            synchronized (this) {
                passwordChangeRequired = identity.mustChangePassword();
            }
            return identity;
        } catch (IOException | InterruptedException ex) { logout(); throw ex; }
        catch (RuntimeException ex) { logout(); throw new ApiFailure(0, "Unexpected login response."); }
        finally { java.util.Arrays.fill(password, '\0'); }
    }

    public Identity startDemo(String role) throws IOException, InterruptedException {
        if (!ROLES.contains(role)) throw new IllegalArgumentException("Unsupported demo role.");
        synchronized (this) {
            logout();
        }
        try {
            JsonObject data = request("POST", "demo/session", Map.of("role", role), false).getAsJsonObject();
            String received = data.get("accessToken").getAsString();
            long seconds = data.get("expiresIn").getAsLong();
            JsonObject ws = data.getAsJsonObject("workspace");
            if (!"Bearer".equalsIgnoreCase(data.get("tokenType").getAsString())
                    || !JWT_PATTERN.matcher(received).matches()
                    || seconds < 1 || seconds > 7200
                    || ws == null) {
                throw new ApiFailure(0, "Unexpected demo session response.");
            }
            DemoSession parsed = parseDemoSession(ws);
            if (!role.equals(parsed.role()) || !parsed.expiresAt().isAfter(Instant.now())) {
                throw new ApiFailure(0, "Unexpected demo workspace metadata.");
            }
            synchronized (this) {
                token = received;
                mode = SessionMode.DEMO;
                expiry = parsed.expiresAt();
                demoSession = parsed;
                passwordChangeRequired = false;
                sessionEpoch++;
            }
            DemoSession verifiedSession = demoMe();
            if (!verifiedSession.workspaceId().equals(parsed.workspaceId()) || !role.equals(verifiedSession.role())) {
                throw new ApiFailure(403, "Demo workspace verification mismatch.");
            }
            Identity identity = me();
            if (!ROLES.contains(identity.role()) || !role.equals(identity.role())
                    || !"staff:1".equals(identity.subject()) || identity.mustChangePassword()) {
                throw new ApiFailure(403, "Invalid demo workspace identity.");
            }
            return identity;
        } catch (IOException | InterruptedException ex) {
            logout();
            throw ex;
        } catch (RuntimeException ex) {
            logout();
            throw new ApiFailure(0, "Unexpected demo session response.");
        }
    }

    public DemoSession demoMe() throws IOException, InterruptedException {
        synchronized (this) {
            if (mode != SessionMode.DEMO) throw new ApiFailure(403, "Demo session is not active.");
        }
        JsonObject ws = request("GET", "demo/me", null, true).getAsJsonObject();
        DemoSession server = parseDemoSession(ws);
        synchronized (this) {
            if (mode == SessionMode.DEMO && demoSession != null) {
                if (!server.workspaceId().equals(demoSession.workspaceId()) || !server.role().equals(demoSession.role())) {
                    logout();
                    throw new ApiFailure(401, "Demo session mismatch.");
                }
                Instant effectiveExpiry = server.expiresAt().isBefore(expiry) ? server.expiresAt() : expiry;
                expiry = effectiveExpiry;
                demoSession = new DemoSession(server.workspaceId(), server.role(), server.createdAt(), effectiveExpiry);
            }
        }
        return server;
    }

    public SampleRecords demoSamples() throws IOException, InterruptedException {
        synchronized (this) {
            if (mode != SessionMode.DEMO) throw new ApiFailure(403, "Sample metadata is unavailable outside Demo Mode.");
        }
        JsonObject data = request("GET", "demo/samples", null, true).getAsJsonObject();
        String label = data.has("label") && !data.get("label").isJsonNull()
                ? data.get("label").getAsString()
                : DEFAULT_SAMPLE_LABEL;
        return new SampleRecords(
                label,
                longSet(data, "rooms"),
                longSet(data, "guests"),
                longSet(data, "bookings"),
                longSet(data, "folios"),
                longSet(data, "payments"),
                longSet(data, "invoices"),
                longSet(data, "services")
        );
    }

    public EndDemoResult endDemo() throws InterruptedException {
        String activeToken;
        synchronized (this) {
            if (mode != SessionMode.DEMO || token == null) {
                logout();
                return new EndDemoResult(false, true, "Local demo session cleared.");
            }
            activeToken = token;
            logout();
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(base.resolve("demo/session"))
                    .timeout(Duration.ofSeconds(5))
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer " + activeToken)
                    .DELETE()
                    .build();
            var pending = http.sendAsync(req, HttpResponse.BodyHandlers.ofByteArray());
            HttpResponse<byte[]> resp;
            try {
                resp = pending.get(5, TimeUnit.SECONDS);
            } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException ex) {
                pending.cancel(true);
                return new EndDemoResult(false, false, "Could not confirm server workspace deletion. Local demo session ended; server cleanup will remove expired data.");
            }
            int code = resp.statusCode();
            if (code >= 200 && code < 300) {
                return new EndDemoResult(true, false, "Demo session ended and temporary workspace deleted.");
            }
            if (code == 401 || code == 404) {
                return new EndDemoResult(false, true, "Demo session was already expired or closed. Local session cleared.");
            }
            return new EndDemoResult(false, false, "Could not confirm temporary workspace cleanup. Local demo session ended.");
        } catch (RuntimeException ex) {
            return new EndDemoResult(false, false, "Unable to connect to clean up the demo workspace. Local demo session ended.");
        }
    }

    public void endDemoBestEffortOnShutdown() {
        String activeToken;
        synchronized (this) {
            if (mode != SessionMode.DEMO || token == null) {
                logout();
                return;
            }
            activeToken = token;
            logout();
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(base.resolve("demo/session"))
                    .timeout(Duration.ofMillis(1500))
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer " + activeToken)
                    .DELETE()
                    .build();
            var pending = http.sendAsync(req, HttpResponse.BodyHandlers.discarding());
            pending.get(1500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // Best-effort cleanup on shutdown; backend reaper cleans abandoned workspaces automatically.
        }
    }

    private static DemoSession parseDemoSession(JsonObject ws) throws ApiFailure {
        try {
            UUID wid = UUID.fromString(ws.get("workspaceId").getAsString());
            String role = ws.get("role").getAsString();
            if (!ROLES.contains(role)) throw new IllegalArgumentException("Invalid role");
            Instant created = Instant.parse(ws.get("createdAt").getAsString());
            Instant expires = Instant.parse(ws.get("expiresAt").getAsString());
            return new DemoSession(wid.toString(), role, created, expires);
        } catch (RuntimeException ex) {
            throw new ApiFailure(0, "Unexpected demo workspace metadata.");
        }
    }

    private static Set<Long> longSet(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return Set.of();
        Set<Long> ids = new HashSet<>();
        for (JsonElement el : obj.getAsJsonArray(key)) {
            if (el != null && el.isJsonPrimitive()) ids.add(el.getAsLong());
        }
        return Set.copyOf(ids);
    }

    public Identity me() throws IOException, InterruptedException {
        Identity i = JSON.fromJson(request("GET", "auth/me", null, true), Identity.class);
        if (i == null || i.subject() == null || i.role() == null || i.fullName() == null) throw new ApiFailure(0, "Invalid identity response.");
        return i;
    }
    private static String page(String path, int offset) {
        if (offset < 0 || offset > 100000) throw new IllegalArgumentException("Invalid page.");
        return path + "?limit=50&offset=" + offset;
    }
    private static long id(long value) { if (value <= 0) throw new IllegalArgumentException("Select a record first."); return value; }
    public JsonArray rooms(int offset) throws IOException, InterruptedException { return request("GET",page("rooms",offset),null,true).getAsJsonArray(); }
    /** Guests whose name, email or phone holds these words; everyone when there are none. */
    public JsonArray guests(String words, int offset) throws IOException, InterruptedException {
        String query = words.isBlank() ? "" : "&q=" + java.net.URLEncoder.encode(words.strip(), StandardCharsets.UTF_8);
        return request("GET",page("guests",offset)+query,null,true).getAsJsonArray();
    }
    public void createRoom(RoomInput input) throws IOException, InterruptedException { request("POST","rooms",input,true); }
    public void updateRoom(long id, RoomInput input) throws IOException, InterruptedException { request("PUT","rooms/"+id(id),input,true); }
    public void roomStatus(long id,String status) throws IOException, InterruptedException { request("PUT","rooms/"+id(id)+"/status",Map.of("status",status),true); }
    public JsonObject createGuest(GuestInput input) throws IOException, InterruptedException { return request("POST","guests",input,true).getAsJsonObject(); }
    public void updateGuest(long guestId, GuestInput input) throws IOException, InterruptedException { request("PUT","guests/"+id(guestId),input,true); }
    public JsonObject booking(long bookingId) throws IOException, InterruptedException { return request("GET","bookings/"+id(bookingId),null,true).getAsJsonObject(); }
    public JsonObject createBooking(BookingInput input) throws IOException, InterruptedException { return request("POST","bookings",input,true).getAsJsonObject(); }
    public void modifyBooking(long id,BookingChange input) throws IOException, InterruptedException { request("PUT","bookings/"+id(id),input,true); }
    public void bookingAction(long id,String action) throws IOException, InterruptedException {
        if (!Set.of("cancel","check-in","check-out").contains(action)) throw new IllegalArgumentException("Invalid action.");
        request("POST","bookings/"+id(id)+"/"+action,null,true);
    }
    public JsonArray staff(int offset) throws IOException, InterruptedException { return request("GET",page("staff",offset),null,true).getAsJsonArray(); }
    public JsonArray audit(int offset) throws IOException, InterruptedException { return request("GET",page("audit",offset),null,true).getAsJsonArray(); }
    public void createStaff(String username,String fullName,String email,String phone,String department,boolean active,char[] temporary) throws IOException, InterruptedException {
        try { request("POST","staff",new StaffCreate(username,fullName,email,phone,department,active,new String(temporary)),true); }
        finally { java.util.Arrays.fill(temporary,'\0'); }
    }
    private record StaffCreate(String username,String fullName,String email,String phone,String department,boolean active,String temporaryPassword) {}
    private record StaffEdit(String fullName,String email,String phone,String department) {}
    public void editStaff(long staffId,String fullName,String email,String phone,String department) throws IOException, InterruptedException {
        request("PUT","staff/"+id(staffId),new StaffEdit(fullName,email,phone,department),true);
    }
    public void setStaffActive(long staffId,boolean active) throws IOException, InterruptedException {
        request("PUT","staff/"+id(staffId)+"/active",Map.of("active",active),true);
    }
    public void resetStaffPassword(long staffId,char[] temporary) throws IOException, InterruptedException {
        try { request("POST","staff/"+id(staffId)+"/reset-password",Map.of("temporaryPassword",new String(temporary)),true); }
        finally { java.util.Arrays.fill(temporary,'\0'); }
    }
    public void changePassword(char[] current,char[] next) throws IOException, InterruptedException {
        try { request("POST","auth/password",Map.of("currentPassword",new String(current),"newPassword",new String(next)),true); logout(); }
        finally { java.util.Arrays.fill(current,'\0'); java.util.Arrays.fill(next,'\0'); }
    }
    public JsonArray operationsRead(String view,Map<String,String> params) throws IOException, InterruptedException {
        if(!view.matches("[a-z-]{1,40}"))throw new IllegalArgumentException("Invalid module");
        String query=params.entrySet().stream().map(e->java.net.URLEncoder.encode(e.getKey(),java.nio.charset.StandardCharsets.UTF_8)+"="+java.net.URLEncoder.encode(e.getValue(),java.nio.charset.StandardCharsets.UTF_8)).collect(java.util.stream.Collectors.joining("&"));
        return request("GET","operations/"+view+(query.isEmpty()?"":"?"+query),null,true).getAsJsonArray();
    }
    /** Returns the hotel day a payment, refund or invoice counts towards; empty for other changes. */
    public String operationsWrite(String action,Map<String,String> params) throws IOException, InterruptedException {
        if(!action.matches("[a-z-]{1,40}"))throw new IllegalArgumentException("Invalid operation");
        JsonElement saved=request("POST","operations/"+action,params,true);
        JsonElement day=saved!=null && saved.isJsonObject()?saved.getAsJsonObject().get("businessDate"):null;
        return day==null || day.isJsonNull()?"":day.getAsString();
    }
    public byte[] invoicePdf(long bookingId) throws IOException, InterruptedException {
        JsonObject data=request("GET","operations/invoice/"+id(bookingId),null,true).getAsJsonObject();
        try{return java.util.Base64.getDecoder().decode(data.get("pdf").getAsString());}catch(RuntimeException e){throw new ApiFailure(0,"Invalid invoice response");}
    }
    /** The short reason our own API gives for a rejected change; anything unexpected falls back to generic text. */
    private static String serverReason(byte[] body) {
        if (body == null || body.length == 0 || body.length > 4096) return null;
        try {
            String text = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject().get("error").getAsString().strip();
            return text.isEmpty() || text.length() > 200 || text.codePoints().anyMatch(Character::isISOControl) ? null : text;
        } catch (RuntimeException ex) {
            return null;
        }
    }
    private JsonElement request(String method, String path, Object body, boolean auth) throws IOException, InterruptedException {
        String activeToken;
        SessionMode activeMode;
        Instant activeExpiry;
        boolean reqChangePw;
        long capturedEpoch;
        synchronized (this) {
            activeToken = token;
            activeMode = mode;
            activeExpiry = expiry;
            reqChangePw = passwordChangeRequired;
            capturedEpoch = sessionEpoch;
            if (auth && (activeToken == null || !Instant.now().isBefore(activeExpiry))) {
                logout();
                throw new ApiFailure(401, activeMode == SessionMode.DEMO
                        ? "Demo session expired or no longer active. Start a new demo session."
                        : "Session expired. Sign in again.");
            }
        }
        String resolvedPath = resolvePath(path, activeMode);
        if (auth && reqChangePw && !(resolvedPath.equals("auth/me") || resolvedPath.equals("auth/password"))) {
            throw new ApiFailure(403, "Replace your temporary password before using hotel operations.");
        }
        // Checking a password or making a hotel takes a server that has just woken up much longer.
        int seconds = Set.of("auth/login", "auth/register", "demo/session").contains(resolvedPath) ? 45 : 20;
        HttpRequest.Builder b = HttpRequest.newBuilder(base.resolve(resolvedPath)).timeout(Duration.ofSeconds(seconds)).header("Accept", "application/json");
        if (auth) b.header("Authorization", "Bearer " + activeToken);
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(JSON.toJson(body)));
        if (body != null) b.header("Content-Type", "application/json");
        var pending = http.sendAsync(b.build(), HttpResponse.BodyHandlers.ofByteArray());
        pendingRequests.add(pending);
        HttpResponse<byte[]> response;
        try {
            response = pending.get(seconds, TimeUnit.SECONDS);
        } catch (java.util.concurrent.CancellationException ex) {
            throw new ApiFailure(0, "Request cancelled because session changed.");
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException ex) {
            pending.cancel(true);
            throw new ApiFailure(0, "Backend unreachable or request timed out. Refresh before retrying any change.");
        } catch (InterruptedException ex) {
            pending.cancel(true);
            throw ex;
        } finally {
            pendingRequests.remove(pending);
        }
        int status = response.statusCode();
        if (status == 401) {
            synchronized (this) {
                if (sessionEpoch == capturedEpoch) logout();
            }
            if (activeMode == SessionMode.DEMO) {
                throw new ApiFailure(401, "Your demo session has expired or is no longer active.");
            }
            throw new ApiFailure(401, auth ? "Session expired or revoked. Sign in again." : "Incorrect credentials or account unavailable.");
        }
        if (status < 200 || status >= 300) {
            if ("demo/session".equals(resolvedPath)) {
                if (status == 404) throw new ApiFailure(404, "Live demo mode is currently disabled on this server.");
                if (status == 429) throw new ApiFailure(429, "Demo workspace limit or creation rate limit reached (up to 2 active workspaces per visitor, 3 starts per minute). Please wait a moment and try again.");
                if (status == 409) throw new ApiFailure(409, "Could not start a demo workspace right now. Please try again.");
            }
            String reason = status == 400 || status == 404 || status == 409 || "auth/register".equals(resolvedPath) && (status == 403 || status == 429) ? serverReason(response.body()) : null;
            throw new ApiFailure(status, reason != null ? reason : switch (status) {
                case 400 -> "Invalid input. Check the entered values.";
                case 403 -> "Access denied for this account.";
                case 404 -> "The requested record could not be found.";
                case 409 -> activeMode == SessionMode.DEMO
                        ? "Conflict: demo limit reached, dates unavailable, or record changed. Refresh and review."
                        : "Conflict: record changed, unavailable, or duplicate. Refresh and review.";
                case 429 -> "Too many requests. Try again later.";
                case 500 -> "Something went wrong. Please try again later.";
                case 502, 503 -> "The service is temporarily unavailable. Please try again.";
                case 504 -> "This is taking longer than expected. Please try again.";
                default -> "Something went wrong. Refresh before retrying a change.";
            });
        }
        byte[] bytes = response.body();
        if (bytes == null || bytes.length == 0 || status == 204) return JsonNull.INSTANCE;
        if (bytes.length > (resolvedPath.startsWith("operations/invoice/") || resolvedPath.startsWith("demo/operations/invoice/") ? 30_000_000 : 2_000_000)) {
            throw new ApiFailure(0, "Response too large.");
        }
        try {
            return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        } catch (JsonParseException ex) {
            throw new ApiFailure(0, "Unexpected server response. Refresh before retrying a change.");
        }
    }
}
