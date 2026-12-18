package ui.connected;

import com.google.gson.*;
import javax.swing.*;
import static ui.connected.ConnectedValues.*;

/** Admin-only staff management and audit views. */
final class StaffAccountsView {
    private final ConnectedWorkspace workspace;

    StaffAccountsView(ConnectedWorkspace workspace) {
        this.workspace = workspace;
    }

    private boolean staffTarget(DataPage p) {
        return workspace.admin() && p.loaded && p.table.getSelectedRow() >= 0 && "STAFF".equals(val(p.record(), "role"));
    }

    JPanel staffPage() {
        if (!workspace.admin() || workspace.isDemo()) throw new IllegalArgumentException();
        DataPage p = new DataPage(workspace, new String[] {
            "staffId", "fullName", "username", "email", "phone", "role", "active", "mustChangePassword", "createdAt"
        }, new String[] {
            "ID", "Full name", "Username", "Email", "Phone", "Role", "Status", "Password change", "Created (IST)"
        }, workspace.api::staff);
        JComboBox<String> state = new JComboBox<>(new String[] {
            "All accounts", "Active", "Inactive"
        });
        p.searchRow.add(state);
        state.addActionListener(e -> {
            String choice = String.valueOf(state.getSelectedItem());
            p.filter = o -> choice.equals("All accounts") || Boolean.toString(choice.equals("Active")).equals(val(o, "active"));
            p.renderRows();
        });
        p.button("Create staff", () -> staffForm(p, false));
        JButton edit = p.button("Edit staff", () -> staffForm(p, true));
        JButton active = p.button("Activate / deactivate", () -> {
            if (!staffTarget(p)) return;
            JsonObject row = p.record();
            long id = p.selectedId();
            boolean next = !Boolean.parseBoolean(val(row, "active"));
            if (workspace.confirm((next ? "Activate" : "Deactivate") + " staff #" + id + "? Existing sessions will be invalidated.")) workspace.mutate(p, () -> {
                workspace.api.setStaffActive(id, next);
                return null;
            });
        });
        JButton reset = p.button("Reset password", () -> {
            if (!staffTarget(p)) return;
            long id = p.selectedId();
            JPasswordField secret = new JPasswordField(22), again = new JPasswordField(22);
            boolean ok = workspace.form("Reset staff password · 12 characters minimum, 72 UTF-8 bytes maximum", new String[] {
                "Temporary password", "Confirm password"
            }, secret, again);
            char[] pw = secret.getPassword(), repeat = again.getPassword();
            clearSecrets(secret, again);
            boolean valid = validNewPassword(pw) && java.util.Arrays.equals(pw, repeat);
            wipe(repeat);
            if (!ok) {
                wipe(pw);
                return;
            }
            if (!valid) {
                wipe(pw);
                workspace.status.setText("Use matching passwords: minimum 12 characters, maximum 72 UTF-8 bytes.");
                return;
            }
            if (workspace.busy) return;
            workspace.mutate(p, () -> {
                workspace.api.resetStaffPassword(id, pw);
                return null;
            }, () -> wipe(pw));
        });
        p.onSelection = () -> {
            boolean allowed = staffTarget(p);
            edit.setEnabled(allowed);
            active.setEnabled(allowed);
            reset.setEnabled(allowed);
        };
        p.onSelection.run();
        return p;
    }

    private void staffForm(DataPage p, boolean edit) {
        if (!workspace.admin() || (edit && !staffTarget(p))) return;
        JsonObject row = edit ? p.record() : new JsonObject();
        long id = edit ? p.selectedId() : 0;
        JTextField name = new JTextField(val(row, "fullName"), 22), user = new JTextField(val(row, "username"), 22), email = new JTextField(val(row, "email"), 22), phone = new JTextField(val(row, "phone"), 22);
        user.setEditable(!edit);
        if (edit) {
            if (!workspace.form("Edit staff account", new String[] {
                "Full name", "Username (fixed)", "Email (optional)", "Phone (optional)"
            }, name, user, email, phone)) return;
            String n = name.getText().strip(), em = optionalText(email), ph = optionalText(phone);
            if (n.isBlank()) throw new IllegalArgumentException();
            workspace.mutate(p, () -> {
                workspace.api.editStaff(id, n, em, ph);
                return null;
            });
            return;
        }
        JPasswordField secret = new JPasswordField(22), again = new JPasswordField(22);
        boolean ok = workspace.form("Create STAFF account · temporary password (12+ characters; max 72 UTF-8 bytes)", new String[] {
            "Full name", "Username", "Email (optional)", "Phone (optional)", "Temporary password", "Confirm password"
        }, name, user, email, phone, secret, again);
        char[] pw = secret.getPassword(), repeat = again.getPassword();
        clearSecrets(secret, again);
        String n = name.getText().strip(), u = user.getText().strip(), em = optionalText(email), ph = optionalText(phone);
        boolean valid = validNewPassword(pw) && java.util.Arrays.equals(pw, repeat) && !n.isBlank() && u.matches("[A-Za-z0-9_.-]{3,80}");
        wipe(repeat);
        if (!ok) {
            wipe(pw);
            return;
        }
        if (!valid) {
            wipe(pw);
            workspace.status.setText("Check name, username (3–80 letters, digits, dot, dash, underscore) and matching passwords.");
            return;
        }
        if (workspace.busy) {
            wipe(pw);
            return;
        }
        workspace.mutate(p, () -> {
            workspace.api.createStaff(u, n, em, ph, pw);
            return null;
        }, () -> wipe(pw));
    }

    JPanel auditPage() {
        if (!workspace.admin()) throw new IllegalArgumentException();
        return new DataPage(workspace, new String[] {
            "auditId", "occurredAt", "actorId", "action", "targetKind", "targetId"
        }, new String[] {
            "Event ID", "Time (IST)", "Actor ID", "Action", "Target type", "Target ID"
        }, workspace.api::audit);
    }
}
