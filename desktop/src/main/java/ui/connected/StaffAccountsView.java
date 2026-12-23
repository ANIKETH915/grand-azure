package ui.connected;

import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

import com.google.gson.JsonObject;
import java.awt.BorderLayout;
import java.security.SecureRandom;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** Who can sign in. Administrators look after staff accounts here, never each other's. */
final class StaffAccountsView extends Page {
    private final JPanel tools = stack(0);
    private final JTextField find;
    private List<JsonObject> people = List.of();
    private String query = "", chosen = "";
    private int show;

    StaffAccountsView(ConnectedWorkspace desk) {
        super(desk);
        find = search("Name, staff ID or department", "", 290, q -> { query = q.toLowerCase(Locale.ENGLISH); draw(); });
        head.add(ends(title("Staff accounts", 33), refreshLink()));
        head.add(rule("gold-line"));
        String hotel = desk.identity.hotelId();
        if (hotel != null) head.add(flow(9, muted("Hotel ID"), strong(hotel), muted("Staff sign in with this, their staff ID and their password.")));
        head.add(messages());
        head.add(tools);
        body(padded(stack(0, waiting(6)), 0, 29, 0, 29));
    }

    @Override void refresh() {
        fetch("staff", () -> {
            List<JsonObject> all = new ArrayList<>();
            for (int o = 0; o < 1000; o += ROWS) if (!all.addAll(list(desk.api.staff(o))) || all.size() < o + ROWS) break;
            return all;
        }, all -> { people = all; draw(); });
    }

    private static boolean active(JsonObject s) { return val(s, "active").equals("true"); }

    private void draw() {
        long on = people.stream().filter(StaffAccountsView::active).count();
        JPanel strip = counts(show, i -> { show = i; draw(); }, "Everyone", null, people.size(), "Can sign in", "good", on, "Switched off", "plain", people.size() - on);
        if (tools.isAncestorOf(find)) { JPanel line = (JPanel) tools.getComponent(0); line.remove(0); line.add(strip, 0); tools.revalidate(); tools.repaint(); }
        else swap(tools, clear(new Fluid.Cols(12, 0, 1, 0, 0).middle(), strip, new JLabel(), find, main("Add staff", "user-plus", () -> form(null))));
        List<JsonObject> shown = people.stream().filter(s -> show == 0 || active(s) == (show == 1)).filter(s -> (val(s, "fullName") + " " + val(s, "username") + " " + val(s, "department")).toLowerCase(Locale.ENGLISH).contains(query)).toList();
        if (shown.isEmpty()) { body(padded(clear(new BorderLayout(), framed(empty("users-round", "Nobody matches."), null)), 0, 29, 20, 29)); return; }
        JsonObject first = shown.stream().filter(s -> val(s, "staffId").equals(chosen)).findFirst().orElse(shown.get(0));
        chosen = val(first, "staffId");
        JPanel lines = stack(0), side = stack(0, person(first));
        for (JsonObject s : shown) {
            Row[] self = new Row[1];
            self[0] = padded(new Row(new Fluid.Cols(14, 0, 1, 0).middle(), val(s, "fullName"), s == first, () -> {
                chosen = val(s, "staffId");
                for (var c : lines.getComponents()) ((Row) c).on(c == self[0]);
                swap(side, person(s));
            }), 10, 18, 11, 16);
            self[0].add(monogram(val(s, "fullName"), 46, false));
            self[0].add(stack(0, strong(val(s, "fullName")), muted(val(s, "username") + ", " + Stays.or(val(s, "department"), val(s, "role").equals("ADMIN") ? "administrator" : "staff"))));
            self[0].add(state(s));
            lines.add(self[0]);
        }
        body(split(framed(lines, null), side));
    }

    private static Chip state(JsonObject s) { return !active(s) ? new Chip("Switched off", "plain", "lock") : val(s, "mustChangePassword").equals("true") ? new Chip("New password needed", "warn", "key-round") : new Chip("Can sign in", "good", "check"); }

    private JPanel person(JsonObject s) {
        String name = val(s, "fullName");
        JPanel c = card(12, plaque(name, val(s, "role").equals("ADMIN") ? "Administrator" : "Staff"), facts(11, "Staff ID", val(s, "username"), "Department", Stays.or(val(s, "department"), "Not given"), "Email", Stays.or(val(s, "email"), "Not given"), "Phone", Stays.or(val(s, "phone"), "Not given"), "Added", displayTimestamp(val(s, "createdAt"))), fact("Sign-in", atEnd(state(s))));
        if (!val(s, "role").equals("STAFF")) { c.add(note("Administrator accounts can't be changed here.", "info")); return c; }
        boolean on = active(s);
        long id = whole(s, "staffId");
        c.add(clear(new Fluid.Cells(8, 150, 2), main("Edit details", "pencil", () -> form(s)), outline("Reset password", "key-round", () -> reset(s))));
        Runnable turn = () -> {
            say("");
            Sheet.ask(desk, on ? "Switch off " + name + "'s account?" : "Let " + name + " sign in again?", on ? "They are signed out everywhere and can't sign in until you switch it on again. Their past work stays recorded." : "They can use their account from now on.", on ? "Switch off" : "Switch on", on, () -> {
                desk.api.setStaffActive(id, !on);
                return "";
            }, d -> saved(name + (on ? " can't sign in any more." : " can sign in again."), ""));
        };
        c.add(clear(new Fluid.Flow(0, .5), on ? danger("Switch off this account", "ban", turn) : link("Let them sign in again", "check", turn)));
        return c;
    }

    private void form(JsonObject old) {
        boolean fresh = old == null;
        JTextField name = input(fresh ? "" : val(old, "fullName"), 120), user = input("", 80), department = input(fresh ? "" : val(old, "department"), 60), email = input(fresh ? "" : val(old, "email"), 254), phone = input(fresh ? "" : val(old, "phone"), 32);
        JTextField secret = input("", 72);
        JCheckBox on = new JCheckBox("Can sign in straight away", true);
        Sheet s = new Sheet(desk, fresh ? "Add staff" : "Edit details", fresh ? null : val(old, "username"), 470);
        s.put(field("Full name", name), fresh ? field("Staff ID", user) : null, field("Department (optional)", department), field("Email (optional)", email), field("Phone (optional)", phone));
        if (fresh) s.put(temporary(secret), para("At least 12 characters. They choose their own when they first sign in."), on);
        say("");
        s.onSave(fresh ? "Add staff" : "Save changes", false, () -> {
            String n = needed(name, "Enter their full name."), e = optionalText(email), p = optionalText(phone), d = optionalText(department);
            if (!fresh) {
                s.send(() -> {
                    desk.api.editStaff(whole(old, "staffId"), n, e, p, d);
                    return "";
                }, done -> saved(n + "'s details are changed.", ""));
                return;
            }
            String u = user.getText().strip();
            if (!u.matches("[A-Za-z0-9_.-]{3,80}")) throw new Mistake("The staff ID needs at least 3 letters or numbers. Dots, dashes and underscores are fine, spaces are not.");
            String pw = chosen(secret);
            boolean active = on.isSelected();
            s.send(() -> {
                desk.api.createStaff(u, n, e, p, d, active, pw.toCharArray());
                return "";
            }, done -> { handOver(n, u, pw); saved(n + "'s account is ready.", ""); });
        });
        s.open();
        secret.setText("");
    }

    // Without letters and digits that look alike, because these are read out or copied by hand.
    private static final String LETTERS = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    /** 16 random characters in groups of four. */
    static String randomPassword() {
        SecureRandom random = new SecureRandom();
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 16; i++) out.append(i > 0 && i % 4 == 0 ? "-" : "").append(LETTERS.charAt(random.nextInt(LETTERS.length())));
        return out.toString();
    }

    private static JPanel temporary(JTextField secret) {
        secret.setPreferredSize(new java.awt.Dimension(200, 42));
        secret.getAccessibleContext().setAccessibleName("Temporary password");
        return field("Temporary password", clear(new Fluid.Cols(8, 1, 0).middle(), secret, outline("Make one", "refresh-cw", () -> secret.setText(randomPassword()))));
    }

    private static String chosen(JTextField secret) {
        if (!validNewPassword(secret.getText().toCharArray())) throw new Mistake("Use at least 12 characters, and no more than 72.");
        return secret.getText();
    }

    /** Shown once, right after a password was given. It isn't stored anywhere and can't be looked up again. */
    private void handOver(String name, String staffId, String password) {
        String hotel = desk.identity.hotelId();
        Sheet s = new Sheet(desk, "Give this to " + name, "The password is shown only now.", 470);
        if (hotel != null) s.put(field("Hotel ID", code(hotel)));
        s.put(field("Staff ID", code(staffId)), field("Temporary password", code(password)), para(desk.isDemo() ? "This account is part of your demo. It can't be used to sign in and is deleted with the demo." : "They sign in on the Staff side and then choose their own password. If this one gets lost, reset it to make another."));
        s.button(main("I've passed it on", null, s::dispose));
        s.open();
    }

    private void reset(JsonObject person) {
        String name = val(person, "fullName");
        JTextField secret = input("", 72);
        Sheet s = new Sheet(desk, "Reset password", name, 450);
        s.put(temporary(secret), para("At least 12 characters. They are signed out now and choose their own password when they sign in."));
        say("");
        s.onSave("Reset password", false, () -> {
            String pw = chosen(secret);
            s.send(() -> {
                desk.api.resetStaffPassword(whole(person, "staffId"), pw.toCharArray());
                return "";
            }, d -> { handOver(name, val(person, "username"), pw); saved(name + "'s password is reset.", ""); });
        });
        s.open();
        secret.setText("");
    }
}
