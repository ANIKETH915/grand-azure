package ui.connected;

import api.HotelApi;
import com.google.gson.*;
import javax.swing.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;
import java.awt.*;
import java.time.LocalDate;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

/** Front desk and reservation list workflows. */
final class BookingsView {
    private final ConnectedWorkspace workspace;

    BookingsView(ConnectedWorkspace workspace) {
        this.workspace = workspace;
    }

    private JsonArray namedBookings(int offset) throws Exception {
        JsonArray bookings = workspace.api.bookings(offset);
        Map<String, String> guestNames = new LinkedHashMap<>(), roomNames = new LinkedHashMap<>();
        for (JsonObject g : workspace.collect(workspace.api::guests)) guestNames.put(val(g, "customerId"), val(g, "fullName"));
        for (JsonObject r : workspace.collect(workspace.api::rooms)) roomNames.put(val(r, "roomId"), val(r, "roomNumber") + " · " + val(r, "roomType"));
        for (JsonElement e : bookings) {
            JsonObject b = e.getAsJsonObject();
            b.addProperty("guestLabel", guestNames.getOrDefault(val(b, "customerId"), "Guest #" + val(b, "customerId")));
            b.addProperty("roomLabel", roomNames.getOrDefault(val(b, "roomId"), "Room ID " + val(b, "roomId")));
        }
        return bookings;
    }

    JPanel bookings(boolean frontDesk) {
        DataPage p = new DataPage(workspace, new String[] {
            "bookingId", "guestLabel", "roomLabel", "checkIn", "checkOut", "guestCount", "nightlyRate", "totalAmount", "bookingStatus", "paymentStatus"
        }, new String[] {
            "Booking ID", "Guest", "Room", "Check-in", "Check-out", "Guests", "Rate (INR)", "Total (INR)", "Status", "Payment"
        }, this::namedBookings, "BOOKING");
        if (frontDesk) {
            ButtonGroup group = new ButtonGroup();
            String[] modes = {
                "Arrivals today", "In-house", "Departures due", "All active stays"
            };
            java.util.function.Function<String, Predicate<JsonObject>> filters = selected -> o -> {
                LocalDate d = today();
                String state = val(o, "bookingStatus");
                return switch (selected) {
                    case "Arrivals today" -> state.equals("CONFIRMED") && due(o, "checkIn", d);
                    case "In-house" -> state.equals("CHECKED_IN");
                    case "Departures due" -> state.equals("CHECKED_IN") && val(o, "checkOut").compareTo(d.toString()) <= 0;
                    default -> java.util.Set.of("CONFIRMED", "CHECKED_IN").contains(state);
                };
            };
            JPanel tabs = wrapRow(6, 3);
            for (String mode : modes) {
                JToggleButton t = new JToggleButton(mode);
                t.setMargin(new Insets(6, 12, 6, 12));
                group.add(t);
                tabs.add(t);
                t.addActionListener(e -> {
                    p.filter = filters.apply(mode);
                    p.renderRows();
                });
                if (mode.equals("Arrivals today")) t.setSelected(true);
            }
            p.filter = filters.apply("Arrivals today");
            JPanel outer = new JPanel(new BorderLayout(8, 8));
            outer.add(tabs, BorderLayout.NORTH);
            outer.add(p, BorderLayout.CENTER);
            bookingButtons(p, true);
            return outer;
        }
        JComboBox<String> state = new JComboBox<>(new String[] {
            "All statuses", "CONFIRMED", "CHECKED_IN", "CHECKED_OUT", "CANCELLED"
        });
        p.searchRow.add(state);
        JTextField from = new JTextField(8), to = new JTextField(8);
        from.setToolTipText("Optional arrival from DD/MM/YYYY");
        to.setToolTipText("Optional arrival through DD/MM/YYYY");
        JPanel dateFilter = wrapRow(6, 3);
        dateFilter.add(safeLabel("Arrival from"));
        dateFilter.add(from);
        dateFilter.add(safeLabel("to"));
        dateFilter.add(to);
        JButton apply = new JButton("Apply dates");
        dateFilter.add(apply);
        final LocalDate[] bounds = {
            null, null
        };
        Runnable filter = () -> {
            String selected = String.valueOf(state.getSelectedItem());
            LocalDate a = bounds[0], b = bounds[1];
            p.filter = o -> {
                LocalDate d = LocalDate.parse(val(o, "checkIn"));
                return(selected.equals("All statuses") || val(o, "bookingStatus").equals(selected)) && (a == null || !d.isBefore(a)) && (b == null || !d.isAfter(b));
            };
            p.renderRows();
        };
        state.addActionListener(e -> filter.run());
        apply.addActionListener(e -> workspace.guarded(() -> {
            LocalDate a = from.getText().isBlank() ? null : parseDate(from.getText()), b = to.getText().isBlank() ? null : parseDate(to.getText());
            if (a != null && b != null && b.isBefore(a)) throw new IllegalArgumentException();
            bounds[0] = a;
            bounds[1] = b;
            filter.run();
        }));
        JPanel outer = new JPanel(new BorderLayout(8, 8));
        outer.add(dateFilter, BorderLayout.NORTH);
        outer.add(p, BorderLayout.CENTER);
        bookingButtons(p, false);
        return outer;
    }

    private void bookingButtons(DataPage p, boolean frontDesk) {
        p.button(frontDesk ? "Walk-in / new reservation" : "New reservation", () -> workspace.openReservation(null));
        JButton detail = p.button("Stay details", () -> {
            JsonObject row = p.record();
            long id = p.selectedId();
            String sampleNote = workspace.isSample("BOOKING", id) ? "\nRecord note: " + workspace.sampleLabel() : "";
            workspace.work(() -> workspace.api.booking(id), b -> workspace.details("Reservation #" + id, "Guest: " + val(row, "guestLabel") + " (ID " + val(b, "customerId") + ")\nRoom: " + val(row, "roomLabel") + "\nCheck-in: " + displayDate(val(b, "checkIn")) + "\nCheck-out: " + displayDate(val(b, "checkOut")) + "\nGuests: " + val(b, "guestCount") + "\nNightly rate: " + money(val(b, "nightlyRate")) + "\nAccommodation total: " + money(val(b, "totalAmount")) + "\nReservation: " + val(b, "bookingStatus") + "\nPayment status: " + val(b, "paymentStatus") + sampleNote), false, () -> {});
        });
        JButton billing = p.button("Open billing", () -> {
            workspace.billingJump = Long.toString(p.selectedId());
            workspace.showPage("Billing");
        });
        JButton modify = p.button("Modify", () -> {
            JsonObject b = p.record();
            if (!editable(b)) throw new IllegalArgumentException();
            long id = p.selectedId();
            JTextField in = new JTextField(displayDate(val(b, "checkIn")), 12), out = new JTextField(displayDate(val(b, "checkOut")), 12), count = new JTextField(val(b, "guestCount"), 6);
            if (!workspace.form("Modify reservation · original nightly rate retained", new String[] {
                "Check-in (DD/MM/YYYY)", "Check-out (DD/MM/YYYY)", "Guests"
            }, in, out, count)) return;
            StayQuery q = stayQuery(in.getText(), out.getText(), count.getText());
            var change = new HotelApi.BookingChange(q.in().toString(), q.out().toString(), q.guests());
            workspace.mutate(p, () -> {
                workspace.api.modifyBooking(id, change);
                return null;
            });
        });
        JButton cancel = p.button("Cancel reservation", () -> bookingTransition(p, "cancel"));
        JButton checkIn = p.button("Check in", () -> bookingTransition(p, "check-in"));
        JButton checkOut = p.button("Check out", () -> bookingTransition(p, "check-out"));
        p.onSelection = () -> {
            detail.setEnabled(p.loaded && p.table.getSelectedRow() >= 0);
            billing.setEnabled(p.loaded && p.table.getSelectedRow() >= 0);
            JsonObject b = null;
            if (p.loaded && p.table.getSelectedRow() >= 0) {
                try {
                    b = p.record();
                } catch (IllegalArgumentException ignored) {}
            }
            modify.setEnabled(b != null && editable(b));
            cancel.setEnabled(b != null && eligible(b, "cancel"));
            checkIn.setEnabled(b != null && eligible(b, "check-in"));
            checkOut.setEnabled(b != null && eligible(b, "check-out"));
        };
        p.onSelection.run();
    }

    private static boolean editable(JsonObject b) {
        return val(b, "bookingStatus").equals("CONFIRMED") && val(b, "paymentStatus").equals("PENDING") && val(b, "checkIn").compareTo(today().toString()) >= 0;
    }

    private static boolean eligible(JsonObject b, String action) {
        return switch (action) {
            case "cancel" -> val(b, "bookingStatus").equals("CONFIRMED") && java.util.Set.of("PENDING", "REFUNDED").contains(val(b, "paymentStatus")) && val(b, "checkIn").compareTo(today().toString()) >= 0;
            case "check-in" -> val(b, "bookingStatus").equals("CONFIRMED") && due(b, "checkIn", today());
            case "check-out" -> val(b, "bookingStatus").equals("CHECKED_IN") && val(b, "checkOut").compareTo(today().toString()) <= 0;
            default -> false;
        };
    }

    private void bookingTransition(DataPage p, String action) {
        JsonObject b = p.record();
        long id = p.selectedId();
        if (!eligible(b, action)) {
            workspace.status.setText("Selected reservation is not eligible for this action.");
            return;
        }
        if (workspace.confirm(action + " reservation #" + id + "?" + (action.equals("check-out") ? " New stays require a settled invoice in Billing." : ""))) workspace.mutate(p, () -> {
            workspace.api.bookingAction(id, action);
            return null;
        });
    }
}
