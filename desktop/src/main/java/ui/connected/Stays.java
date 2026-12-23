package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import api.HotelApi;
import com.google.gson.JsonObject;
import java.awt.Component;
import java.time.LocalDate;
import java.util.Set;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** What a booking's state means, what the desk may do with it today, and the questions asked first. */
final class Stays {
    private Stays() {}

    /** A booking as the bill lists give it, with its guest and room. */
    static String status(JsonObject b) { return val(b, "booking_status"); }

    /** Can still arrive today: the arrival date has come and the booked stay has not ended. Late guests count too. */
    static boolean canArrive(JsonObject b, LocalDate today) {
        return status(b).equals("CONFIRMED") && !day(b, "check_in").isAfter(today) && day(b, "check_out").isAfter(today);
    }

    /** Before the booked date a guest can leave only once the early departure is invoiced. */
    static boolean canLeave(JsonObject b, LocalDate today) {
        return status(b).equals("CHECKED_IN") && (!day(b, "check_out").isAfter(today) || !val(b, "invoice_id").isEmpty());
    }

    static boolean canChange(JsonObject b, LocalDate today) {
        return status(b).equals("CONFIRMED") && val(b, "payment_status").equals("PENDING") && !day(b, "check_in").isBefore(today);
    }

    static boolean canCancel(JsonObject b) { return status(b).equals("CONFIRMED") && Set.of("PENDING", "REFUNDED").contains(val(b, "payment_status")); }

    static Chip chip(JsonObject b) {
        LocalDate today = today(), in = day(b, "check_in"), out = day(b, "check_out");
        return switch (status(b)) {
            case "CONFIRMED" -> in.isBefore(today) ? new Chip(out.isAfter(today) ? "Late" : "Didn't arrive", "bad", "clock") : new Chip(in.equals(today) ? "Arriving today" : "Confirmed", "good", "calendar-check");
            case "CHECKED_IN" -> out.isBefore(today) ? new Chip("Overdue to leave", "bad", "clock") : out.equals(today) ? new Chip("Leaving today", "info", "log-out") : new Chip("Checked in", "info", "bed-double");
            case "CHECKED_OUT" -> new Chip("Checked out", "plain", "check");
            case "CANCELLED" -> new Chip("Cancelled", "bad", "ban");
            default -> new Chip(readable(status(b)), "plain", null);
        };
    }

    static Chip payment(String status) {
        return switch (status) {
            case "PAID" -> new Chip("Paid", "good", "circle-check");
            case "PARTIAL" -> new Chip("Part paid", "warn", "circle-dashed");
            case "PENDING" -> new Chip("Not paid", "warn", "triangle-alert");
            default -> new Chip(readable(status), "plain", "undo-2");
        };
    }

    /** A cancelled booking has nothing to pay, so its payment state would only mislead. */
    static JPanel chips(JsonObject b, Component sample) {
        boolean cancelled = status(b).equals("CANCELLED");
        return flow(7, chip(b), cancelled && val(b, "payment_status").equals("PENDING") ? null : payment(val(b, "payment_status")), sample);
    }

    static Chip room(String status) {
        return switch (status) {
            case "AVAILABLE" -> new Chip("Free", "good", null);
            case "OCCUPIED" -> new Chip("Occupied", "info", null);
            case "CLEANING" -> new Chip("Cleaning", "warn", null);
            case "MAINTENANCE" -> new Chip("Under repair", "bad", null);
            default -> new Chip(readable(status), "plain", null);
        };
    }

    /** Says plainly when the guest is late or leaving early. The booked dates and price never change here. */
    static String question(JsonObject b, String action, LocalDate today) {
        String room = "Room " + val(b, "room_number"), in = val(b, "check_in"), out = val(b, "check_out");
        return switch (action) {
            case "check-in" -> room + ", " + nights(in, out) + ", leaving " + displayDate(out) + "." + (day(b, "check_in").isBefore(today) ? " This guest was due " + displayDate(in) + ". The booked dates and price stay the same." : "");
            case "check-out" -> room + " will go to housekeeping for cleaning." + (day(b, "check_out").isAfter(today) ? " This guest was booked until " + displayDate(out) + ". The room can be sold again from today." : "");
            default -> room + " will be free for other guests on " + stay(in, out) + ". This can't be undone.";
        };
    }

    static void act(Page page, JsonObject b, String action) {
        String who = val(b, "guest"), room = val(b, "room_number");
        long id = whole(b, "booking_id");
        String heading = switch (action) { case "check-in" -> "Check in " + who + "?"; case "check-out" -> "Check out " + who + "?"; default -> "Cancel " + who + "'s booking?"; };
        String yes = switch (action) { case "check-in" -> "Check in"; case "check-out" -> "Check out"; default -> "Cancel booking"; };
        String done = switch (action) {
            case "check-in" -> who + " is checked in to room " + room + ".";
            case "check-out" -> who + " is checked out. Room " + room + " is waiting for cleaning.";
            default -> who + "'s booking is cancelled.";
        };
        page.say("");
        Sheet.ask(page.desk, heading, question(b, action, today()), yes, action.equals("cancel"), () -> {
            page.desk.api.bookingAction(id, action);
            return "";
        }, ok -> page.saved(done, ""));
    }

    static void changeDates(Page page, JsonObject b) {
        DateBox in = new DateBox(day(b, "check_in"), false), out = new DateBox(day(b, "check_out"), false);
        JTextField guests = input(val(b, "guest_count"), 2);
        Sheet s = new Sheet(page.desk, "Change this booking", val(b, "guest") + ", room " + val(b, "room_number"), 460);
        s.put(clear(new Fluid.Cols(12, 1, 1), field("Arrives", in), field("Leaves", out)), field("Guests", guests), note("The price per night stays the same. The total follows the new number of nights.", "info"));
        page.say("");
        s.onSave("Save changes", false, () -> {
            LocalDate a = in.date(), z = out.date();
            checkStay(a, z);
            var change = new HotelApi.BookingChange(a.toString(), z.toString(), count(guests, 1, 20, "Enter between 1 and 20 guests."));
            s.send(() -> {
                page.desk.api.modifyBooking(whole(b, "booking_id"), change);
                return "";
            }, ok -> page.saved("The booking is changed.", ""));
        });
        s.open();
    }

    /** What the desk can do with this booking now, the next thing first. */
    static JPanel actions(Page page, JsonObject b, Runnable details) {
        LocalDate today = today();
        String id = val(b, "booking_id");
        JPanel all = stack(12);
        boolean arrive = canArrive(b, today), inside = status(b).equals("CHECKED_IN"), leave = canLeave(b, today);
        // Once a bill is open, a stay can only end after its final invoice is issued.
        boolean blocked = leave && val(b, "billing_required").equals("true") && val(b, "invoice_id").isEmpty();
        if (arrive && day(b, "check_in").isBefore(today)) all.add(note("This guest is late. They can still check in, with the same dates and price.", "warn"));
        if (status(b).equals("CONFIRMED") && !day(b, "check_out").isAfter(today)) all.add(note("The booked stay has already ended. Cancel this booking and make a new one.", "warn"));
        if (blocked) all.add(note(val(b, "payment_status").equals("PAID") ? "The bill is paid. Issue its invoice before check-out." : "Settle the bill and issue the invoice before check-out.", "warn"));
        Runnable bill = () -> page.desk.open("Billing", "bill:" + id);
        JPanel first = clear(new Fluid.Cells(8, 118, 2)), next = stack(0);
        if (arrive) next.add(main("Check in", "check", () -> act(page, b, "check-in")));
        if (blocked) next.add(main("Open bill", "receipt", bill));
        else if (leave) next.add(main("Check out", "log-out", () -> act(page, b, "check-out")));
        if (!blocked) first.add(outline("Open bill", "receipt", bill));
        if (details != null) first.add(outline("Details", "file-text", details));
        if (next.getComponentCount() > 0) all.add(next);
        all.add(first);
        JPanel more = clear(new Fluid.Flow(14, .5));
        if (inside && !leave) more.add(link("Leaving early", "door-open", bill));
        if (canChange(b, today)) more.add(link("Change dates", "calendar-cog", () -> changeDates(page, b)));
        if (canCancel(b)) more.add(danger("Cancel booking", "ban", () -> act(page, b, "cancel")));
        if (more.getComponentCount() > 0) all.add(more);
        return all;
    }

    /** One booking's sheet beside the list. */
    static JPanel paper(Page page, JsonObject b) {
        String id = val(b, "booking_id");
        return new Paper(true, 11,
                centre(title(val(b, "guest"), 24)), centre(words("Booking #" + id, bold(BODY), "gold-ink")), rule("gold-line"),
                ends(stack(0, strong("Room " + val(b, "room_number")), muted(readable(val(b, "room_type")))), stack(0, right(words(rupees(val(b, "total_amount")), bold(20), "text")), right(muted("Room total")))), rule("gold-line"),
                clear(new Fluid.Flow(7, .5), chips(b, page.sample("BOOKING", id)).getComponents()),
                facts(9, "Stay", stay(val(b, "check_in"), val(b, "check_out")), "Nights", nights(val(b, "check_in"), val(b, "check_out")), "Guests", many(whole(b, "guest_count"), "guest"), "Rate per night", rupees(val(b, "nightly_rate"))),
                actions(page, b, () -> details(page, b)));
    }

    static void details(Page page, JsonObject b) {
        long id = whole(b, "booking_id");
        page.fetch("details", () -> page.desk.api.booking(id), full -> {
            Sheet s = new Sheet(page.desk, val(b, "guest"), "Booking #" + id, 480);
            String in = val(b, "check_in"), out = val(b, "check_out"), came = val(full, "actualCheckIn"), went = val(full, "actualCheckOut");
            s.put(chips(b, page.sample("BOOKING", String.valueOf(id))), section("Stay"), facts(8,
                    "Arrives", weekday(day(b, "check_in")) + ", " + displayDate(in), "Leaves", weekday(day(b, "check_out")) + ", " + displayDate(out),
                    "Checked in", came.isEmpty() ? "" : displayTimestamp(came), "Checked out", went.isEmpty() ? "" : displayTimestamp(went), "Nights", nights(in, out), "Guests", many(whole(b, "guest_count"), "guest")),
                    section("Room"), facts(8, "Room", val(b, "room_number"), "Type", readable(val(b, "room_type")), "Floor", val(b, "floor")),
                    section("Guest"), facts(8, "Phone", or(val(b, "guest_phone"), "Not given"), "Email", or(val(b, "guest_email"), "Not given")),
                    section("Money"), facts(8, "Rate per night", money(val(b, "nightly_rate")), "Room total", money(val(b, "total_amount")), "Invoice", val(b, "invoice_number"), "Invoice total", val(b, "invoice_total").isEmpty() ? "" : money(val(b, "invoice_total"))));
            s.button(outline("Close", null, s::dispose));
            s.open();
        });
    }

    static JPanel section(String name) { return stack(6, strong(name), rule("gold-line")); }

    static String or(String value, String instead) { return value.isEmpty() ? instead : value; }
}
