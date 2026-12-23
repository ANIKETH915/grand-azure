package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import java.util.HashMap;
import java.util.Map;
import javax.swing.*;

/** The hotel's own details, and how they look at the top of an invoice. */
final class HotelView extends Page {
    HotelView(ConnectedWorkspace desk) {
        super(desk);
        head.add(ends(title("Hotel details", 33), refreshLink()));
        head.add(rule("gold-line"));
        head.add(messages());
        body(open(waiting(5)));
    }

    @Override void refresh() {
        fetch("settings", () -> {
            Map<String, String> m = new HashMap<>();
            for (var r : rows("settings", Map.of())) m.put(val(r, "setting_key"), val(r, "setting_value"));
            return m;
        }, this::draw);
    }

    private void draw(Map<String, String> now) {
        JTextField name = input(now.getOrDefault("hotel_name", ""), 120), address = input(now.getOrDefault("hotel_address", ""), 255), taxId = input(now.getOrDefault("hotel_tax_id", ""), 40), tax = input(now.getOrDefault("room_tax_pct", ""), 6), in = input(now.getOrDefault("check_in_time", ""), 5), out = input(now.getOrDefault("check_out_time", ""), 5);
        Words shownName = centre(title("", 25)), shownTax = centre(muted(""));
        JPanel shownAddress = stack(0);
        Runnable preview = () -> {
            shownName.setText(Stays.or(name.getText().strip(), "Hotel name"));
            swap(shownAddress, centred(Stays.or(address.getText().strip(), "Address")));
            shownTax.setText(taxId.getText().isBlank() ? " " : "Tax ID: " + taxId.getText().strip());
            revalidate();
        };
        onChange(name, preview);
        onChange(address, preview);
        onChange(taxId, preview);
        preview.run();
        JPanel trouble = stack(0);
        JPanel form = card(15, trouble, field("Hotel name", name), field("Address", address), clear(new Fluid.Cells(14, 200, 2), field("Tax ID (optional)", taxId), field("Room tax (%)", tax), field("Check-in time (like 14:00)", in), field("Check-out time (like 11:00)", out)),
                clear(new Fluid.Flow(0), main("Save details", "check", () -> {
                    swap(trouble);
                    try {
                        Map<String, String> next = pairs("hotelName", needed(name, "Enter the hotel's name."), "hotelAddress", needed(address, "Enter the address."), "taxId", taxId.getText().strip(), "roomTaxPct", amount(tax, "0", "100", "Enter the room tax as a number from 0 to 100.").toPlainString(), "checkInTime", time(in), "checkOutTime", time(out));
                        say("");
                        Sheet.ask(desk, "Save these details?", "New bills will use them. A bill that is already open keeps the room tax it started with.", "Save details", false, operation("settings-save", next), d -> saved("The hotel's details are saved.", ""));
                    } catch (Mistake wrong) {
                        swap(trouble, note(wrong.getMessage(), "bad"));
                    }
                })));
        JPanel letter = stack(12, DashboardView.strongTitle("On the invoice"), new Paper(true, 9, shownName, shownAddress, shownTax, rule("gold-line"), centre(words("TAX INVOICE", spaced(bold(14), .1), "gold-ink"))), para("Printed on every new invoice."));
        body(open(clear(new Fluid.Cols(24, 1.5, 1).under(780), form, letter)));
    }

    private static String time(JTextField f) {
        String s = f.getText().strip();
        if (!s.matches("([01]\\d|2[0-3]):[0-5]\\d")) throw new Mistake("Write the time like 14:00.");
        return s;
    }
}
