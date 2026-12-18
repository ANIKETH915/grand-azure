package ui.connected;

import api.HotelApi;
import com.google.gson.*;
import javax.swing.*;
import static ui.connected.ConnectedValues.*;

/** Guest directory, contact editing and stay history. */
final class GuestsView {
    private final ConnectedWorkspace workspace;

    GuestsView(ConnectedWorkspace workspace) {
        this.workspace = workspace;
    }

    JPanel guests() {
        DataPage p = new DataPage(workspace, new String[] {
            "customerId", "fullName", "email", "phone", "address"
        }, new String[] {
            "Guest ID", "Name", "Email", "Phone", "Address"
        }, workspace.api::guests, "GUEST");
        p.button("Add guest", () -> guestForm(p, null));
        JButton edit = p.button("Edit guest", () -> guestForm(p, p.record()));
        JButton details = p.button("Guest details / history", () -> guestDetails(p.record()));
        JButton reservation = p.button("New reservation", () -> workspace.openReservation(p.record()));
        p.onSelection = () -> {
            boolean selected = p.loaded && p.table.getSelectedRow() >= 0;
            edit.setEnabled(selected);
            details.setEnabled(selected);
            reservation.setEnabled(selected);
        };
        p.onSelection.run();
        return p;
    }

    private void guestForm(DataPage p, JsonObject old) {
        boolean edit = old != null;
        long id = edit ? Long.parseLong(val(old, "customerId")) : 0;
        JTextField name = new JTextField(edit ? val(old, "fullName") : "", 26), email = new JTextField(edit ? val(old, "email") : "", 26), phone = new JTextField(edit ? val(old, "phone") : "", 26), address = new JTextField(edit ? val(old, "address") : "", 26);
        if (!workspace.form(edit ? "Edit guest" : "Add guest", new String[] {
            "Full name", "Email (required)", "Phone (optional)", "Address (optional)"
        }, name, email, phone, address)) return;
        if (name.getText().isBlank() || email.getText().isBlank()) throw new IllegalArgumentException();
        var in = new HotelApi.GuestInput(name.getText().strip(), email.getText().strip(), phone.getText().strip(), address.getText().strip());
        workspace.mutate(p, () -> {
            if (edit) workspace.api.updateGuest(id, in);
            else workspace.api.createGuest(in);
            return null;
        });
    }

    private void guestDetails(JsonObject guest) {
        String guestId = val(guest, "customerId");
        String guestNote = workspace.isSample("GUEST", guestId) ? "\nRecord note: " + workspace.sampleLabel() : "";
        workspace.work(() -> workspace.collect(workspace.api::bookings), stays -> {
            StringBuilder info = new StringBuilder("Guest #" + guestId + " | " + val(guest, "fullName") + "\nEmail: " + val(guest, "email") + "\nPhone: " + val(guest, "phone") + "\nAddress: " + val(guest, "address") + guestNote + "\n\nStay history (latest " + stays.size() + " hotel reservations scanned)\n");
            int matches = 0;
            for (JsonObject b : stays) if (val(b, "customerId").equals(guestId)) {
                matches++;
                String staySample = workspace.isSample("BOOKING", val(b, "bookingId")) ? " | " + workspace.sampleLabel() : "";
                info.append("#").append(val(b, "bookingId")).append(" | Room ID ").append(val(b, "roomId")).append(" | ").append(displayDate(val(b, "checkIn"))).append(" – ").append(displayDate(val(b, "checkOut"))).append(" | ").append(val(b, "bookingStatus")).append(" | ").append(money(val(b, "totalAmount"))).append(staySample).append("\n");
            }
            if (matches == 0) info.append("No matching stays in the loaded records.\n");
            if (stays.size() >= SNAPSHOT_LIMIT) info.append("\nPartial history: only latest 250 hotel reservations scanned.");
            workspace.details("Guest details", info.toString());
        }, false, () -> {});
    }
}
