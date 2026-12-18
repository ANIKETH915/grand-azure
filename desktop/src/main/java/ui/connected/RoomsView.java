package ui.connected;

import api.HotelApi;
import com.google.gson.*;
import javax.swing.*;
import java.math.BigDecimal;
import static ui.connected.ConnectedValues.*;

/** Room list, editing and readiness workflows. */
final class RoomsView {
    private final ConnectedWorkspace workspace;

    RoomsView(ConnectedWorkspace workspace) {
        this.workspace = workspace;
    }

    JPanel rooms() {
        DataPage p = new DataPage(workspace, new String[] {
            "roomId", "roomNumber", "roomType", "floor", "price", "capacity", "status"
        }, new String[] {
            "ID", "Room", "Type", "Floor", "Rate (INR)", "Capacity", "Status"
        }, workspace.api::rooms, "ROOM");
        JComboBox<String> category = new JComboBox<>(new String[] {
            "All categories", "STANDARD", "DELUXE", "SUITE", "LUXURY_SUITE", "PRESIDENTIAL_SUITE"
        });
        JComboBox<String> state = new JComboBox<>(new String[] {
            "All statuses", "AVAILABLE", "OCCUPIED", "CLEANING", "MAINTENANCE"
        });
        p.searchRow.add(category);
        p.searchRow.add(state);
        Runnable filter = () -> {
            String c = String.valueOf(category.getSelectedItem()), t = String.valueOf(state.getSelectedItem());
            p.filter = o -> (c.equals("All categories") || c.equals(val(o, "roomType"))) && (t.equals("All statuses") || t.equals(val(o, "status")));
            p.renderRows();
        };
        category.addActionListener(e -> filter.run());
        state.addActionListener(e -> filter.run());
        JButton details = p.button("Room details", () -> {
            JsonObject r = p.record();
            String note = workspace.isSample("ROOM", val(r, "roomId")) ? "\nRecord note: " + workspace.sampleLabel() : "";
            workspace.details("Room " + val(r, "roomNumber"), "Category: " + val(r, "roomType") + "\nFloor: " + val(r, "floor") + "\nCapacity: " + val(r, "capacity") + "\nNightly rate: " + money(val(r, "price")) + "\nPhysical status: " + val(r, "status") + note);
        });
        java.util.List<JButton> selectionActions = new java.util.ArrayList<>();
        selectionActions.add(details);
        if (workspace.admin()) {
            p.button("Add room", () -> roomForm(p, false));
            selectionActions.add(p.button("Edit room", () -> roomForm(p, true)));
            selectionActions.add(p.button("Set status", () -> {
                long id = p.selectedId();
                Object choice = JOptionPane.showInputDialog(workspace, "New physical status", "Room status", JOptionPane.PLAIN_MESSAGE, null, new String[] {
                    "AVAILABLE", "CLEANING", "MAINTENANCE"
                }, "AVAILABLE");
                if (choice != null) workspace.mutate(p, () -> {
                    workspace.api.roomStatus(id, choice.toString());
                    return null;
                });
            }));
        } else if (workspace.housekeeping()) selectionActions.add(p.button("Mark ready", () -> {
            long id = p.selectedId();
            if (!p.value(6).equals("CLEANING")) {
                workspace.status.setText("Only a room awaiting cleaning may be marked ready by staff.");
                return;
            }
            if (workspace.confirm("Mark selected room ready?")) workspace.mutate(p, () -> {
                workspace.api.roomStatus(id, "AVAILABLE");
                return null;
            });
        }));
        p.onSelection = () -> {
            boolean has = p.loaded && p.table.getSelectedRow() >= 0;
            for (JButton action : selectionActions) action.setEnabled(has && (!action.getText().equals("Mark ready") || p.value(6).equals("CLEANING")));
        };
        p.onSelection.run();
        return p;
    }

    private void roomForm(DataPage p, boolean edit) {
        long id = edit ? p.selectedId() : 0;
        JTextField number = new JTextField(edit ? p.value(1) : ""), floor = new JTextField(edit ? p.value(3) : "1"), rate = new JTextField(edit ? p.value(4) : "3500.00"), capacity = new JTextField(edit ? p.value(5) : "2");
        JComboBox<String> type = new JComboBox<>(new String[] {
            "STANDARD", "DELUXE", "SUITE", "LUXURY_SUITE", "PRESIDENTIAL_SUITE"
        });
        if (edit) type.setSelectedItem(p.value(2));
        if (!workspace.form(edit ? "Edit room" : "Add room", new String[] {
            "Room number", "Type", "Floor", "Rate (INR)", "Capacity"
        }, number, type, floor, rate, capacity)) return;
        HotelApi.RoomInput input = new HotelApi.RoomInput(number.getText().strip(), String.valueOf(type.getSelectedItem()), Integer.parseInt(floor.getText().strip()), new BigDecimal(rate.getText().strip()), Integer.parseInt(capacity.getText().strip()));
        workspace.mutate(p, () -> {
            if (edit) workspace.api.updateRoom(id, input);
            else workspace.api.createRoom(input);
            return null;
        });
    }
}
