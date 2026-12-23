package com.grandazure.backend.service.operations;

import com.grandazure.backend.service.AuthService;
import com.grandazure.backend.service.ReservationService;
import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static java.math.RoundingMode.HALF_UP;

final class BillingOperations extends OperationsSupport {
    BillingOperations(JdbcTemplate db, AuthService auth, ReservationService reservations) {
        super(db, auth, reservations);
    }

    private static final java.time.format.DateTimeFormatter STAMP = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    record Line(String description, BigDecimal gross, BigDecimal taxRate) {}

    record Bill(BigDecimal subtotal, BigDecimal discount, BigDecimal tax, BigDecimal total, BigDecimal received, BigDecimal refunded, BigDecimal due, List<Map<String, Object>> lines) {}

    Map<String, Object> booking(long id, boolean lock) {
        return one("SELECT b.*,c.full_name AS guest_name,c.phone AS guest_phone,c.email AS guest_email,c.address AS guest_address,r.room_number,r.room_type,r.floor FROM bookings b JOIN customers c USING(customer_id) JOIN rooms r USING(room_id) WHERE booking_id=?" + (lock ? " FOR UPDATE OF b" : ""), id);
    }

    Map<String, Object> invoice(long id) {
        return one("SELECT id,booking_id,issued_at,business_date,snapshot,total FROM ga_invoices WHERE booking_id=?", id);
    }

    boolean invoiced(long id) {
        return exists("SELECT EXISTS(SELECT 1 FROM ga_invoices WHERE booking_id=?)", id);
    }

    Map<String, Object> open(long id) {
        Map<String, Object> b = booking(id, true);
        if (!Set.of("CONFIRMED", "CHECKED_IN").contains(b.get("booking_status"))) throw conflict("Only active reservations can be billed");
        if (invoiced(id)) throw conflict("Invoice is already finalized");
        if (!exists("SELECT EXISTS(SELECT 1 FROM ga_folios WHERE booking_id=?)", id)) db.update("INSERT INTO ga_folios(booking_id,room_tax_pct) VALUES (?,?)", id, roomTax());
        db.update("UPDATE bookings SET billing_required=true WHERE booking_id=?", id);
        return b;
    }

    Bill calculate(long id, Map<String, Object> b) {
        return calculate(id, b, String.valueOf(b.get("room_number")));
    }

    Bill calculate(long id, Map<String, Object> b, String roomLabel) {
        Map<String, Object> f = one("SELECT * FROM ga_folios WHERE booking_id=?", id);
        var charges = db.queryForList("SELECT * FROM ga_charges WHERE booking_id=? ORDER BY id", id);
        BigDecimal received = sum("SELECT COALESCE(sum(amount),0) FROM payments WHERE booking_id=?", id), refunded = sum("SELECT COALESCE(sum(r.amount),0) FROM ga_refunds r JOIN payments p USING(payment_id) WHERE p.booking_id=?", id);
        return calculate(b, roomLabel, f, charges, received, refunded);
    }

    /** The one bill calculation, on records already read, so reports can load many bills in a few queries. */
    static Bill calculate(Map<String, Object> b, String roomLabel, Map<String, Object> f, List<Map<String, Object>> charges, BigDecimal received, BigDecimal refunded) {
        var source = new ArrayList<Line>();
        source.add(new Line("Room " + roomLabel + " | " + b.get("check_in") + " to " + b.get("check_out"), num(b, "total_amount"), num(f, "room_tax_pct")));
        for (var c : charges) source.add(new Line(c.get("description") + " x " + c.get("quantity"), num(c, "unit_price").multiply(num(c, "quantity")), num(c, "tax_pct")));
        BigDecimal subtotal = source.stream().map(Line::gross).reduce(ZERO, BigDecimal::add), discount = num(f, "discount");
        if (discount.compareTo(subtotal)> 0) throw conflict("Discount exceeds charges");
        BigDecimal left = discount, remainingGross = subtotal, tax = ZERO;
        var lines = new ArrayList<Map<String, Object>>();
        for (Line l : source) {
            BigDecimal share = remainingGross.signum() == 0 ? ZERO : left.multiply(l.gross()).divide(remainingGross, 2, HALF_UP).min(l.gross()).min(left);
            left = left.subtract(share);
            remainingGross = remainingGross.subtract(l.gross());
            BigDecimal taxable = l.gross().subtract(share), lt = taxable.multiply(l.taxRate()).divide(HUNDRED, 2, HALF_UP);
            tax = tax.add(lt);
            lines.add(Map.of("description", l.description(), "gross", l.gross(), "discount", share, "tax_pct", l.taxRate(), "tax", lt, "total", taxable.add(lt)));
        }
        BigDecimal total = subtotal.subtract(discount).add(tax);
        if (total.compareTo(new BigDecimal("999999999999.99"))> 0) throw conflict("Folio total exceeds supported limit");
        return new Bill(subtotal, discount, tax, total, received, refunded, total.subtract(received).add(refunded), lines);
    }

    /** Amount still due on every open bill (active stay, not yet invoiced). */
    BigDecimal openBalance() {
        String open = " JOIN bookings b USING(booking_id) WHERE b.booking_status IN ('CONFIRMED','CHECKED_IN') AND NOT EXISTS(SELECT 1 FROM ga_invoices i WHERE i.booking_id=b.booking_id)";
        var charges = new HashMap<Object, List<Map<String, Object>>>();
        for (var c : db.queryForList("SELECT c.* FROM ga_charges c JOIN ga_folios f USING(booking_id)" + open + " ORDER BY c.id")) charges.computeIfAbsent(c.get("booking_id"), k -> new ArrayList<>()).add(c);
        BigDecimal outstanding = ZERO;
        for (var row : db.queryForList("SELECT f.*,b.check_in,b.check_out,b.total_amount,COALESCE((SELECT sum(p.amount) FROM payments p WHERE p.booking_id=b.booking_id),0) AS received,COALESCE((SELECT sum(r.amount) FROM ga_refunds r JOIN payments p USING(payment_id) WHERE p.booking_id=b.booking_id),0) AS refunded FROM ga_folios f" + open)) outstanding = outstanding.add(calculate(row, "", row, charges.getOrDefault(row.get("booking_id"), List.of()), num(row, "received"), num(row, "refunded")).due().max(ZERO));
        return outstanding;
    }

    void paymentState(long id, Bill f) {
        String s = f.received().subtract(f.refunded()).signum() == 0 ? (f.received().signum()> 0 ? "REFUNDED" : "PENDING") : (f.due().signum() == 0 ? "PAID" : "PARTIAL");
        db.update("UPDATE bookings SET payment_status=? WHERE booking_id=?", s, id);
    }

    List<Map<String, Object>> billRows(long id) {
        var b = booking(id, false);
        if ("CANCELLED".equals(b.get("booking_status"))) return List.of(Map.of("booking_id", id, "guest", b.get("guest_name"), "room", b.get("room_number"), "status", "CANCELLED", "due", ZERO));
        if (!exists("SELECT EXISTS(SELECT 1 FROM ga_folios WHERE booking_id=?)", id)) return List.of(Map.of("booking_id", id, "guest", b.get("guest_name"), "room", b.get("room_number"), "room_amount", b.get("total_amount"), "status", "NOT_OPEN"));
        if (invoiced(id)) {
            var i = invoice(id);
            BigDecimal invTotal = num(i, "total");
            long invId = ((Number) i.get("id")).longValue();
            String number = String.format(Locale.ROOT, "GA-%08d", invId);
            String snapText = i.get("snapshot") == null ? "" : i.get("snapshot").toString();
            FrozenSnapshot frozen = parseSnapshot(snapText, b);
            BigDecimal received = sum("SELECT COALESCE(sum(amount),0) FROM payments WHERE booking_id=?", id);
            BigDecimal refunded = sum("SELECT COALESCE(sum(r.amount),0) FROM ga_refunds r JOIN payments p USING(payment_id) WHERE p.booking_id=?", id);
            BigDecimal due = invTotal.subtract(received).add(refunded);
            Bill verified = null;
            if (exists("SELECT EXISTS(SELECT 1 FROM ga_folios WHERE booking_id=?)", id)) {
                try {
                    Bill candidate = calculate(id, b, frozen.room());
                    if (candidate.total().compareTo(invTotal) == 0) verified = candidate;
                } catch (ResponseStatusException ignored) {}
            }
            var summary = new LinkedHashMap<String, Object>();
            summary.put("invoice_id", invId);
            summary.put("invoice_number", number);
            summary.put("issued_at", i.get("issued_at"));
            summary.put("booking_id", id);
            summary.put("guest", frozen.guest());
            summary.put("guest_phone", frozen.phone());
            summary.put("guest_email", frozen.email());
            summary.put("room", frozen.room());
            summary.put("room_type", frozen.roomType());
            summary.put("check_in", b.get("check_in"));
            summary.put("check_out", b.get("check_out"));
            summary.put("nightly_rate", b.get("nightly_rate"));
            if (verified != null) {
                summary.put("subtotal", verified.subtotal());
                summary.put("discount", verified.discount());
                summary.put("tax", verified.tax());
                summary.put("structured_available", true);
            } else {
                summary.put("structured_available", false);
                summary.put("structured_note", "Itemized ledger records are unavailable or differ from the archived invoice total. Displaying the original preserved invoice document and recorded payments.");
            }
            summary.put("total", invTotal);
            summary.put("received", received);
            summary.put("refunded", refunded);
            summary.put("due", due);
            summary.put("status", "ISSUED");
            summary.put("snapshot", snapText);
            var out = new ArrayList<Map<String, Object>>();
            out.add(summary);
            if (verified != null) out.addAll(verified.lines());
            return out;
        }
        var f = calculate(id, b);
        var out = new ArrayList<Map<String, Object>>();
        var summary = new LinkedHashMap<String, Object>(Map.of("booking_id", id, "guest", b.get("guest_name"), "subtotal", f.subtotal(), "discount", f.discount(), "tax", f.tax(), "total", f.total(), "received", f.received(), "refunded", f.refunded(), "due", f.due(), "status", "OPEN"));
        summary.put("check_in", b.get("check_in"));
        summary.put("check_out", b.get("check_out"));
        summary.put("booking_status", b.get("booking_status"));
        summary.put("early_departure", earlyDeparture(b));
        out.add(summary);
        out.addAll(f.lines());
        return out;
    }

    /** The guest is in the hotel and the booked departure date has not come yet. */
    private static boolean earlyDeparture(Map<String, Object> b) {
        return "CHECKED_IN".equals(b.get("booking_status")) && today().isBefore(LocalDate.parse(b.get("check_out").toString()));
    }

    static String inr(BigDecimal x) {
        return "INR " + x.setScale(2, HALF_UP).toPlainString();
    }

    private record FrozenSnapshot(String guest, String phone, String email, String room, String roomType) {}

    private static String safeField(Object val) {
        return val == null ? "" : val.toString().strip();
    }

    private static FrozenSnapshot parseSnapshot(String snap, Map<String, Object> fallback) {
        String guest = safeField(fallback.get("guest_name"));
        String room = safeField(fallback.get("room_number"));
        String phone = "";
        String email = "";
        String roomType = "";
        for (String line : snap.split("\\R")) {
            if (line.startsWith("Guest: ")) {
                int split = line.indexOf(" | Room: ");
                if (split > 7) {
                    guest = line.substring(7, split).strip();
                    room = line.substring(split + 9).strip();
                } else {
                    guest = line.substring(7).strip();
                }
            } else if (line.startsWith("Room Type: ")) {
                for (String part : line.split(" \\| ")) {
                    if (part.startsWith("Room Type: ")) roomType = part.substring(11).strip();
                    else if (part.startsWith("Phone: ")) phone = part.substring(7).strip();
                    else if (part.startsWith("Email: ")) email = part.substring(7).strip();
                }
            }
        }
        return new FrozenSnapshot(guest, phone, email, room, roomType);
    }

    String snapshot(long id, Map<String, Object> b, Bill f) {
        StringBuilder s = new StringBuilder();
        s.append(setting("hotel_name")).append('\n').append(setting("hotel_address")).append('\n');
        if (!setting("hotel_tax_id").isBlank()) s.append("Tax ID: ").append(setting("hotel_tax_id")).append('\n');
        s.append("Guest invoice / statement | Reservation #").append(id).append('\n').append("Guest: ").append(b.get("guest_name")).append(" | Room: ").append(b.get("room_number")).append('\n').append("Stay: ").append(b.get("check_in")).append(" to ").append(b.get("check_out")).append('\n');
        if (b.get("actual_check_in") instanceof java.sql.Timestamp t) s.append("Arrived: ").append(STAMP.format(t.toInstant().atZone(ZONE))).append(" IST\n");
        s.append(earlyDeparture(b) ? "Early departure: " : "Departure: ").append(today()).append('\n');
        s.append("Room Type: ").append(safeField(b.get("room_type"))).append(" | Phone: ").append(safeField(b.get("guest_phone"))).append(" | Email: ").append(safeField(b.get("guest_email"))).append('\n');
        s.append("Issued: ").append(today()).append(" (IST)\n\n");
        for (var line : f.lines()) s.append(line.get("description")).append('\n').append("  Gross ").append(inr(num(line, "gross"))).append(" | Discount ").append(inr(num(line, "discount"))).append(" | Tax ").append(line.get("tax_pct")).append("%: ").append(inr(num(line, "tax"))).append(" | Total ").append(inr(num(line, "total"))).append('\n');
        s.append("\nSubtotal: ").append(inr(f.subtotal())).append("\nDiscount: ").append(inr(f.discount())).append("\nTax: ").append(inr(f.tax())).append("\nTotal: ").append(inr(f.total())).append("\nPayments: ").append(inr(f.received())).append("\nRefunds: ").append(inr(f.refunded())).append("\nBalance: ").append(inr(f.due())).append('\n');
        for (var p : db.queryForList("SELECT payment_method,amount,to_char(payment_date AT TIME ZONE 'Asia/Kolkata','YYYY-MM-DD HH24:MI') || ' IST' AS paid_at,transaction_id FROM payments WHERE booking_id=? ORDER BY payment_id", id)) s.append(p.get("payment_method")).append(" | ").append(inr(num(p, "amount"))).append(" | ").append(p.get("paid_at")).append(" | Ref ").append(p.get("transaction_id")).append('\n');
        for (var r : db.queryForList("SELECT r.amount,to_char(r.created_at AT TIME ZONE 'Asia/Kolkata','YYYY-MM-DD HH24:MI') || ' IST' AS paid_at,r.reason FROM ga_refunds r JOIN payments p USING(payment_id) WHERE p.booking_id=? ORDER BY r.id", id)) s.append("REFUND | ").append(inr(num(r, "amount"))).append(" | ").append(r.get("paid_at")).append(" | Ref ").append(r.get("reason")).append('\n');
        return s.toString();
    }

    Map<String, Object> invoicePdf(String subject, long bookingId) {
        actor(subject, false);
        var row = invoice(bookingId);
        String number = String.format(Locale.ROOT, "GA-%08d", ((Number) row.get("id")).longValue());
        byte[] pdf = InvoiceDocument.render(number, row.get("snapshot").toString());
        return Map.of("filename", number + ".pdf", "pdf", Base64.getEncoder().encodeToString(pdf));
    }

    private record FolioWhere(String sql, List<Object> args, boolean invoicedSort) {}

    private static FolioWhere folioWhere(Map<String, String> p) {
        StringBuilder w = new StringBuilder(" WHERE 1=1");
        var args = new ArrayList<Object>();
        String q = optional(p, "q", 120);
        if (!q.isEmpty()) {
            String pat = likePattern(q);
            w.append(" AND (LOWER(c.full_name) LIKE ? ESCAPE '\\' OR LOWER(COALESCE(c.phone,'')) LIKE ? ESCAPE '\\' OR LOWER(COALESCE(c.email,'')) LIKE ? ESCAPE '\\' OR LOWER(r.room_number) LIKE ? ESCAPE '\\' OR CAST(b.booking_id AS text) LIKE ? ESCAPE '\\' OR COALESCE(CAST(i.id AS text),'') LIKE ? ESCAPE '\\' OR COALESCE('ga-'||lpad(i.id::text,8,'0'),'') LIKE ? ESCAPE '\\')");
            for (int n = 0; n < 7; n++) args.add(pat);
        }
        String status = optional(p, "status", 40);
        if (!status.isEmpty() && !"ALL".equals(status)) {
            if ("COMPLETED".equals(status)) status = "CHECKED_OUT";
            if (!Set.of("CONFIRMED", "CHECKED_IN", "CHECKED_OUT", "CANCELLED").contains(status)) throw bad("Invalid status filter");
            w.append(" AND b.booking_status=?");
            args.add(status);
        }
        String pay = optional(p, "paymentStatus", 40);
        if (!pay.isEmpty() && !"ALL".equals(pay)) {
            if (!Set.of("PENDING", "PARTIAL", "PAID", "REFUNDED").contains(pay)) throw bad("Invalid payment status filter");
            w.append(" AND b.payment_status=?");
            args.add(pay);
        }
        String invOnly = optional(p, "invoicedOnly", 10);
        boolean invoicedSort = false;
        if (!invOnly.isEmpty()) {
            if ("true".equals(invOnly)) {
                w.append(" AND i.id IS NOT NULL");
                invoicedSort = true;
            } else if ("false".equals(invOnly)) w.append(" AND i.id IS NULL");
            else throw bad("Invalid invoicedOnly filter");
        }
        if (!optional(p, "customerId", 20).isEmpty()) {
            w.append(" AND b.customer_id=?");
            args.add(id(p, "customerId"));
        }
        if (!optional(p, "bookingId", 20).isEmpty()) {
            w.append(" AND b.booking_id=?");
            args.add(id(p, "bookingId"));
        }
        String roomNumber = optional(p, "roomNumber", 20);
        if (!roomNumber.isEmpty()) {
            w.append(" AND LOWER(r.room_number) LIKE ? ESCAPE '\\'");
            args.add(likePattern(roomNumber));
        }
        String invNum = optional(p, "invoiceNumber", 40);
        if (!invNum.isEmpty()) {
            String pat = likePattern(invNum);
            w.append(" AND i.id IS NOT NULL AND ('ga-'||lpad(i.id::text,8,'0') LIKE ? ESCAPE '\\' OR CAST(i.id AS text) LIKE ? ESCAPE '\\')");
            args.add(pat);
            args.add(pat);
        }
        if (!optional(p, "year", 10).isEmpty()) {
            int y = integer(p, "year", 1900, 2100);
            w.append(" AND b.check_in<=? AND b.check_out>=?");
            args.add(LocalDate.of(y, 12, 31));
            args.add(LocalDate.of(y, 1, 1));
        }
        LocalDate from = optional(p, "from", 20).isEmpty() ? null : historyDate(p, "from");
        LocalDate to = optional(p, "to", 20).isEmpty() ? null : historyDate(p, "to");
        if (from != null && to != null && to.isBefore(from)) throw bad("End date cannot be before start date");
        if (from != null) {
            w.append(" AND b.check_out>=?");
            args.add(from);
        }
        if (to != null) {
            w.append(" AND b.check_in<=?");
            args.add(to);
        }
        if (!optional(p, "checkIn", 20).isEmpty()) {
            w.append(" AND b.check_in=?");
            args.add(historyDate(p, "checkIn"));
        }
        if (!optional(p, "checkOut", 20).isEmpty()) {
            w.append(" AND b.check_out=?");
            args.add(historyDate(p, "checkOut"));
        }
        if (!optional(p, "checkOutBy", 20).isEmpty()) {
            w.append(" AND b.check_out<=?");
            args.add(historyDate(p, "checkOutBy"));
        }
        return new FolioWhere(w.toString(), args, invoicedSort || "issued".equals(optional(p, "sort", 20)));
    }

    private static final String FOLIO_FROM = " FROM bookings b JOIN customers c USING(customer_id) JOIN rooms r USING(room_id) LEFT JOIN ga_invoices i USING(booking_id)";

    List<Map<String, Object>> folios(Map<String, String> p, int limit, int offset) {
        FolioWhere f = folioWhere(p);
        var args = new ArrayList<Object>(f.args());
        args.add(limit);
        args.add(offset);
        String order = f.invoicedSort() ? " ORDER BY i.issued_at DESC NULLS LAST, i.id DESC NULLS LAST, b.booking_id DESC" : " ORDER BY b.booking_id DESC";
        return db.queryForList("SELECT b.booking_id,c.customer_id,c.full_name AS guest,c.phone AS guest_phone,c.email AS guest_email,r.room_id,r.room_number,r.room_type,r.floor,b.check_in,b.check_out,b.guest_count,b.nightly_rate,b.total_amount,b.booking_status,b.payment_status,b.billing_required,i.id AS invoice_id,i.issued_at,i.total AS invoice_total,CASE WHEN i.id IS NOT NULL THEN 'GA-'||lpad(i.id::text,8,'0') ELSE NULL END AS invoice_number" + FOLIO_FROM + f.sql() + order + " LIMIT ? OFFSET ?", args.toArray());
    }

    List<Map<String, Object>> foliosCount(Map<String, String> p) {
        FolioWhere f = folioWhere(p);
        long total = db.queryForObject("SELECT count(*)" + FOLIO_FROM + f.sql(), Long.class, f.args().toArray());
        return List.of(Map.of("total", total));
    }

    List<Map<String, Object>> bill(Map<String, String> p) {
        return billRows(id(p, "bookingId"));
    }

    List<Map<String, Object>> payments(Map<String, String> p) {
        return db.queryForList("SELECT p.payment_id,p.payment_method,p.amount,p.transaction_id,p.payment_date," + PAYMENT_DAY + " AS business_date,COALESCE((SELECT sum(r.amount) FROM ga_refunds r WHERE r.payment_id=p.payment_id),0) AS refunded FROM payments p WHERE booking_id=? ORDER BY payment_id", id(p, "bookingId"));
    }

    List<Map<String, Object>> catalog(int limit, int offset) {
        return db.queryForList("SELECT * FROM ga_service_catalog ORDER BY id LIMIT ? OFFSET ?", limit, offset);
    }

    void openFolio(Map<String, String> p, long actor) {
        financialLock();
        long id = id(p, "bookingId");
        open(id);
        event(actor, "FOLIO_OPENED", "BOOKING", id);
    }

    void charge(Map<String, String> p, long actor) {
        financialLock();
        long id = id(p, "bookingId");
        var b = open(id);
        if (!"CHECKED_IN".equals(b.get("booking_status"))) throw conflict("Check in before posting services");
        long service = id(p, "serviceId");
        var item = one("SELECT * FROM ga_service_catalog WHERE id=? AND active FOR SHARE", service);
        if (db.queryForObject("SELECT count(*) FROM ga_charges WHERE booking_id=?", Integer.class, id) >= 500) throw conflict("Maximum 500 service lines per folio");
        db.update("INSERT INTO ga_charges(booking_id,service_id,description,category,quantity,unit_price,tax_pct,request_id,actor_id) VALUES (?,?,?,?,?,?,?,?,?)", id, service, item.get("name"), item.get("category"), integer(p, "quantity", 1, 1000), item.get("price"), item.get("tax_pct"), requestId(p), actor);
        paymentState(id, calculate(id, b));
        event(actor, "SERVICE_CHARGED", "BOOKING", id);
    }

    void payment(Map<String, String> p, long actor) {
        financialLock();
        long id = id(p, "bookingId");
        UUID reqId = requestId(p);
        BigDecimal amt = positive(p, "amount");
        String method = choice(p, "method", METHODS), ref = text(p, "reference", 100);
        var prior = db.queryForList("SELECT booking_id,payment_method,amount,transaction_id FROM payments WHERE request_id=?", reqId);
        if (!prior.isEmpty()) {
            var row = prior.get(0);
            boolean samePayload = ((Number) row.get("booking_id")).longValue() == id
                    && method.equals(row.get("payment_method"))
                    && num(row, "amount").compareTo(amt) == 0
                    && ref.equalsIgnoreCase(safeField(row.get("transaction_id")));
            throw conflict(samePayload ? "Duplicate payment request" : "Conflicting payload for existing payment request ID");
        }
        var b = open(id);
        var f = calculate(id, b);
        if (amt.compareTo(f.due())> 0) throw conflict("Payment exceeds outstanding balance");
        if (exists("SELECT EXISTS(SELECT 1 FROM payments WHERE LOWER(btrim(transaction_id))=LOWER(?))", ref)) throw conflict("Duplicate transaction reference");
        db.update("INSERT INTO payments(booking_id,payment_method,amount,transaction_id,request_id,business_date) VALUES (?,?,?,?,?,?)", id, method, amt, ref, reqId, businessDay());
        paymentState(id, calculate(id, b));
        event(actor, "PAYMENT_RECORDED", "BOOKING", id);
    }

    void discount(Map<String, String> p, long actor) {
        financialLock();
        long id = id(p, "bookingId");
        var b = open(id);
        BigDecimal amount = amount(p, "amount");
        if (amount.compareTo(calculate(id, b).subtotal())> 0) throw bad("Discount exceeds charges");
        db.update("UPDATE ga_folios SET discount=?,discount_reason=? WHERE booking_id=?", amount, text(p, "reason", 240), id);
        paymentState(id, calculate(id, b));
        event(actor, "DISCOUNT_UPDATED", "BOOKING", id);
    }

    void refund(Map<String, String> p, long actor) {
        financialLock();
        long payment = id(p, "paymentId");
        var pay = one("SELECT * FROM payments WHERE payment_id=?", payment);
        long id = ((Number) pay.get("booking_id")).longValue();
        var b = open(id);
        BigDecimal amount = positive(p, "amount"), already = sum("SELECT COALESCE(sum(amount),0) FROM ga_refunds WHERE payment_id=?", payment);
        if (amount.add(already).compareTo(num(pay, "amount"))> 0) throw conflict("Refund exceeds received payment");
        db.update("INSERT INTO ga_refunds(payment_id,amount,reason,request_id,actor_id,business_date) VALUES (?,?,?,?,?,?)", payment, amount, text(p, "reason", 240), requestId(p), actor, businessDay());
        paymentState(id, calculate(id, b));
        event(actor, "REFUND_RECORDED", "BOOKING", id);
    }

    void finalizeInvoice(Map<String, String> p, long actor) {
        financialLock();
        long id = id(p, "bookingId");
        var b = open(id);
        if (!"CHECKED_IN".equals(b.get("booking_status"))) throw conflict("Only a checked-in guest can be invoiced");
        // The invoice closes the bill for good, so leaving before the booked date has to be stated.
        boolean early = earlyDeparture(b);
        if (early && !"true".equals(p.get("earlyDeparture"))) throw conflict("This guest is booked until " + b.get("check_out") + ". Confirm the early departure to issue the invoice now.");
        var f = calculate(id, b);
        if (f.due().signum() != 0) throw conflict("Settle outstanding or excess balance before finalizing");
        if (setting("hotel_address").isBlank()) throw conflict("Configure hotel address first");
        db.update("INSERT INTO ga_invoices(booking_id,snapshot,total,actor_id,business_date) VALUES (?,?,?,?,?)", id, snapshot(id, b, f), f.total(), actor, businessDay());
        db.update("UPDATE bookings SET payment_status='PAID' WHERE booking_id=?", id);
        event(actor, early ? "EARLY_INVOICE_ISSUED" : "INVOICE_ISSUED", "BOOKING", id);
    }

    void serviceSave(Map<String, String> p, long actor) {
        String name = text(p, "name", 120), category = text(p, "category", 60);
        BigDecimal price = amount(p, "price"), tax = tax(p, "taxPct");
        boolean active = choice(p, "active", Set.of("true", "false")).equals("true");
        long id;
        if (optional(p, "id", 20).isEmpty()) {
            id = db.queryForObject("INSERT INTO ga_service_catalog(name,category,price,tax_pct,active) VALUES (?,?,?,?,?) RETURNING id", Long.class, name, category, price, tax, active);
        } else {
            id = id(p, "id");
            if (db.update("UPDATE ga_service_catalog SET name=?,category=?,price=?,tax_pct=?,active=? WHERE id=?", name, category, price, tax, active, id) != 1) throw error(HttpStatus.NOT_FOUND, "Service not found");
        }
        event(actor, "SERVICE_SAVED", "SERVICE", id);
    }
}
