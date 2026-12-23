package com.grandazure.backend;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Bills, payments, refunds, invoices and the daily closing. */
class MoneyTest extends HotelTest {
    private long stayWithBill(int nights) {
        long booking = bookingFrom(room(), 0, nights);
        checkIn(booking).expect(200);
        operation("staff", "open-folio", "bookingId", booking).expect(200);
        return booking;
    }

    @Test
    void theBillAddsUp() {
        operation("admin", "service-save", "name", "Laundry", "category", "Laundry", "price", "99.99", "taxPct", "18", "active", "true").expect(200);
        long service = db.queryForObject("SELECT max(id) FROM ga_service_catalog", Long.class), booking = stayWithBill(2);
        operation("staff", "charge", "bookingId", booking, "serviceId", service, "quantity", "3").expect(200);
        var bill = bill(booking).expect(200);
        same("2299.97", bill.money("subtotal"));
        same("293.99", bill.money("tax"));
        same("2593.96", bill.money("total"));

        operation("admin", "discount", "bookingId", booking, "amount", "2300", "reason", "Too much").expect(400);
        operation("admin", "discount", "bookingId", booking, "amount", "229.97", "reason", "Goodwill").expect(200);
        bill = bill(booking).expect(200);
        same("229.97", bill.money("discount"));
        same("0", bill.money("total").subtract(bill.money("subtotal").subtract(bill.money("discount")).add(bill.money("tax"))));
        pay(booking, "500");
        same("0", bill.money("total").subtract(bill(booking).money("due")).subtract(new java.math.BigDecimal("500")));
        assertEquals("PARTIAL", db.queryForObject("SELECT payment_status FROM bookings WHERE booking_id=?", String.class, booking));
    }

    @Test
    void aRepeatedPaymentIsTakenOnce() {
        long booking = stayWithBill(1);
        Object[] same = {"bookingId", booking, "amount", "100", "method", "CASH", "reference", "R-1", "requestId", UUID.randomUUID()};
        operation("staff", "payment", same).expect(200);
        operation("staff", "payment", same).expect(409);
        Object[] changed = same.clone();
        changed[3] = "200";
        operation("staff", "payment", changed).expect(409);
        operation("staff", "payment", "bookingId", booking, "amount", "100", "method", "CASH", "reference", "r-1").expect(409);
        operation("staff", "payment", "bookingId", booking, "amount", "5000", "method", "CASH", "reference", "R-2").expect(409);
        operation("staff", "payment", "bookingId", booking, "amount", "-5", "method", "CASH", "reference", "R-3").expect(400);
        assertEquals(1, db.queryForObject("SELECT count(*) FROM payments", Integer.class));
    }

    @Test
    void refundsNeedAnAdministratorAndNeverExceedThePayment() {
        long booking = stayWithBill(1);
        pay(booking, "1000");
        long payment = db.queryForObject("SELECT payment_id FROM payments", Long.class);
        operation("staff", "refund", "paymentId", payment, "amount", "10", "reason", "Asked").expect(403);
        operation("admin", "refund", "paymentId", payment, "amount", "1000.01", "reason", "Too much").expect(409);
        UUID id = UUID.randomUUID();
        operation("admin", "refund", "paymentId", payment, "amount", "600", "reason", "Overpaid", "requestId", id).expect(200);
        operation("admin", "refund", "paymentId", payment, "amount", "300", "reason", "Overpaid", "requestId", id).expect(409);
        operation("admin", "refund", "paymentId", payment, "amount", "500", "reason", "Too much").expect(409);
        same("720", bill(booking).money("due"));
    }

    @Test
    void moneyAfterClosingCountsTowardsTheNextDay() {
        long booking = stayWithBill(1);
        pay(booking, "120");
        operation("staff", "close-day", "counted", "120", "notes", "Counted").expect(403);
        operation("admin", "close-day", "counted", "100", "notes", "Counted").expect(409);
        operation("admin", "close-day", "counted", "120", "notes", "Counted").expect(200);
        operation("admin", "close-day", "counted", "0", "notes", "Again").expect(409);
        var closed = db.queryForMap("SELECT * FROM ga_closings");

        String tomorrow = today().plusDays(1).toString();
        var late = operation("staff", "payment", "bookingId", booking, "amount", "1000", "method", "CASH", "reference", "LATE").expect(200);
        assertEquals(tomorrow, late.text("businessDate"));
        operation("staff", "finalize", "bookingId", booking, "earlyDeparture", "true").expect(200);

        assertEquals(closed, db.queryForMap("SELECT * FROM ga_closings"));
        same("120", get("admin", "/operations/analytics?from=" + today() + "&to=" + today()).money("collections"));
        var next = get("admin", "/operations/closing");
        assertEquals(tomorrow, next.text("from"));
        same("1000", next.money("collections"));
        same("1120", next.money("invoice_total"));
        // The clock time stays honest: only the hotel day moves.
        assertEquals(today().toString(), db.queryForObject("SELECT (max(payment_date) AT TIME ZONE 'Asia/Kolkata')::date::text FROM payments", String.class));
        checkOut(booking).expect(200);
    }

    @Test
    void anInvoiceIsAFixedPdf() {
        long booking = stayWithBill(1);
        pay(booking, "1120");
        operation("staff", "finalize", "bookingId", booking, "earlyDeparture", "true").expect(200);
        var file = get("staff", "/operations/invoice/" + booking).expect(200);
        assertTrue(file.text("filename").matches("GA-\\d{8}\\.pdf"));
        byte[] pdf = Base64.getDecoder().decode(file.text("pdf"));
        String raw = new String(pdf, StandardCharsets.ISO_8859_1);
        assertTrue(raw.startsWith("%PDF-") && raw.stripTrailing().endsWith("%%EOF"));
        assertEquals(1, raw.split("/Type\\s*/Page\\b", -1).length - 1, "A short stay fits on one page");

        operation("staff", "payment", "bookingId", booking, "amount", "1", "method", "CASH", "reference", "AFTER").expect(409);
        operation("admin", "discount", "bookingId", booking, "amount", "1", "reason", "After").expect(409);
        operation("admin", "settings-save", "hotelName", "New Name", "hotelAddress", "2 New Road", "taxId", "", "roomTaxPct", "20", "checkInTime", "14:00", "checkOutTime", "11:00").expect(200);
        same("1120", bill(booking).money("total"));
        assertTrue(bill(booking).text("snapshot").startsWith("Test Hotel"));
        get("staff", "/operations/invoice/" + stayWithBill(1)).expect(404);
    }
}
