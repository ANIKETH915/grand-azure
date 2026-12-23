package ui.connected;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** What the desk is offered for a stay, how it asks the server, and what happens to a payment whose answer is lost. */
class StayRulesTest {
    private final LocalDate today = ConnectedValues.today();

    private JsonObject stay(String status, int in, int out) {
        JsonObject b = new JsonObject();
        b.addProperty("booking_status", status);
        b.addProperty("payment_status", "PENDING");
        b.addProperty("room_number", "204");
        b.addProperty("check_in", today.plusDays(in).toString());
        b.addProperty("check_out", today.plusDays(out).toString());
        return b;
    }

    @Test
    void aLateGuestCanStillArriveUntilTheStayEnds() {
        assertTrue(Stays.canArrive(stay("CONFIRMED", 0, 2), today));
        assertTrue(Stays.canArrive(stay("CONFIRMED", -2, 1), today));
        assertFalse(Stays.canArrive(stay("CONFIRMED", 1, 2), today));
        assertFalse(Stays.canArrive(stay("CONFIRMED", -2, 0), today));
        assertFalse(Stays.canArrive(stay("CANCELLED", 0, 2), today));
        assertFalse(Stays.canArrive(stay("CHECKED_OUT", 0, 2), today));
    }

    @Test
    void leavingEarlyNeedsItsInvoiceFirst() {
        JsonObject early = stay("CHECKED_IN", -1, 2);
        assertFalse(Stays.canLeave(early, today));
        early.addProperty("invoice_id", 7);
        assertTrue(Stays.canLeave(early, today));
        assertTrue(Stays.canLeave(stay("CHECKED_IN", -1, 0), today));
    }

    @Test
    void theQuestionSaysWhenAStayIsUnusual() {
        assertTrue(Stays.question(stay("CONFIRMED", -1, 2), "check-in", today).contains("dates and price stay the same"));
        assertFalse(Stays.question(stay("CONFIRMED", 0, 2), "check-in", today).contains("was due"));
        assertTrue(Stays.question(stay("CHECKED_IN", -1, 2), "check-out", today).contains("was booked until"));
        assertFalse(Stays.question(stay("CHECKED_IN", -1, 0), "check-out", today).contains("was booked until"));
    }

    @Test
    void theServerFindsArrivalsAndDepartures() {
        assertEquals(Map.of("status", "CONFIRMED", "to", today.toString()), BookingsView.scope(1, today));
        assertEquals(Map.of("status", "CHECKED_IN", "checkOutBy", today.toString()), BookingsView.scope(3, today));
        assertTrue(BookingsView.scope(0, today).isEmpty());
    }

    @Test
    void aRetriedPaymentKeepsItsIdentity() {
        PendingWrite pending = new PendingWrite();
        String id = pending.requestIdFor("payment{amount=100}"), reference = pending.reference();
        assertEquals(id, pending.requestIdFor("payment{amount=100}"));
        assertEquals(reference, pending.reference());
        assertNotEquals(id, pending.requestIdFor("payment{amount=200}"));
        pending.settled();
        assertNotEquals(id, pending.requestIdFor("payment{amount=100}"));
        assertNotEquals(reference, pending.reference());
    }

    @Test
    void moneyAndDatesReadTheIndianWay() {
        assertEquals("₹12,34,567.50", ConnectedValues.money("1234567.5"));
        assertEquals("−₹250.00", ConnectedValues.money("-250"));
        assertEquals("₹3,200", ConnectedValues.rupees("3200.00"));
        assertEquals("22 – 24 Dec 2026", ConnectedValues.stay("2026-12-22", "2026-12-24"));
        assertEquals("Room 102, 30 Dec 2026 – 2 Jan 2027", ConnectedValues.billLine("Room 102 | 2026-12-30 to 2027-01-02"));
        assertEquals(LocalDate.of(2026, 12, 24), ConnectedValues.parseDate("24/12/2026"));
        assertThrows(IllegalArgumentException.class, () -> ConnectedValues.checkStay(today.minusDays(1), today));
        assertThrows(IllegalArgumentException.class, () -> ConnectedValues.checkStay(today, today.plusDays(31)));
    }

    @Test
    void aSpreadsheetNeverRunsWhatAGuestTyped() {
        JsonObject row = new JsonObject();
        row.addProperty("guest", "=HYPERLINK(\"x\")");
        row.addProperty("due", "-20.50");
        assertEquals("\uFEFFguest,due\r\n\"'=HYPERLINK(\"\"x\"\")\",\"-20.50\"\r\n", Page.csv(List.of(row)));
    }
}
