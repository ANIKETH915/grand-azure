package ui.connected;

import api.HotelApi;
import com.google.gson.*;
import javax.swing.*;
import java.awt.*;
import java.math.BigDecimal;
import static ui.connected.ConnectedTheme.*;
import static ui.connected.ConnectedUi.*;
import static ui.connected.ConnectedValues.*;

/** Guided reservation workflow with date and availability guards. */
final class ReservationPage extends JPanel {
    private final ConnectedWorkspace workspace;

    private final JTextField in = new JTextField(today().format(DISPLAY_DATE), 10), out = new JTextField(today().plusDays(1).format(DISPLAY_DATE), 10);
    private final JComboBox<Integer> count = new JComboBox<>(java.util.stream.IntStream.rangeClosed(1, 20).boxed().toArray(Integer[]::new));
    private final JLabel guestLabel = reservationLabel("No guest selected"), searchNote = reservationLabel("Search dates to load available rooms."), summary = reservationLabel("Select a room after searching dates.");
    private final JButton confirm = new JButton("Confirm reservation");
    private final DataPage rooms;
    private JsonObject guest;
    private StayQuery searched;
    ReservationPage(ConnectedWorkspace workspace, JsonObject initialGuest) {
        super(new BorderLayout(8, 8));
        this.workspace = workspace;
        JPanel form = new BookingForm();
        guest = initialGuest;
        count.setSelectedItem(2);
        JPanel top = stack();
        top.add(heading("New reservation", 23));
        top.add(reservationLabel("Select guest, enter stay dates, choose an available room, then confirm."));
        JPanel people = new JPanel(new BorderLayout(12, 0));
        surface(people, 8);
        people.add(guestLabel, BorderLayout.CENTER);
        JPanel guestActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        JButton choose = new JButton("Select guest");
        choose.addActionListener(e -> workspace.guarded(this::chooseGuest));
        guestActions.add(choose);
        JButton addGuest = new JButton("Guest directory");
        addGuest.addActionListener(e -> workspace.guarded(() -> workspace.showPage("Guests")));
        guestActions.add(addGuest);
        people.add(guestActions, BorderLayout.EAST);
        top.add(Box.createVerticalStrut(5));
        top.add(people);
        JPanel dates = new JPanel(new GridBagLayout());
        surface(dates, 8);
        GridBagConstraints gc = new GridBagConstraints();
        gc.gridy = 0;
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.anchor = GridBagConstraints.SOUTH;
        gc.insets = new Insets(0, 0, 0, 10);
        gc.weightx = 1;
        gc.gridx = 0;
        dates.add(reservationField("Check-in (DD/MM/YYYY)", in), gc);
        gc.gridx = 1;
        dates.add(reservationField("Check-out (DD/MM/YYYY)", out), gc);
        gc.gridx = 2;
        gc.weightx = .35;
        dates.add(reservationField("Guests", count), gc);
        JButton find = new JButton("Search availability");
        primary(find);
        find.addActionListener(e -> workspace.guarded(this::searchRooms));
        gc.gridx = 3;
        gc.weightx = 0;
        gc.insets = new Insets(0, 0, 0, 0);
        dates.add(find, gc);
        top.add(Box.createVerticalStrut(5));
        top.add(dates);
        top.add(searchNote);
        alignStack(top);
        form.add(top, BorderLayout.NORTH);
        rooms = new DataPage(workspace, new String[] {
            "roomId", "roomNumber", "roomType", "floor", "price", "capacity", "status"
        }, new String[] {
            "ID", "Room", "Category", "Floor", "Rate (INR)", "Capacity", "Physical status"
        }, offset -> {
            StayQuery q = searched;
            if (q == null) throw new IllegalArgumentException();
            return workspace.api.available(q.in(), q.out(), q.guests(), offset);
        }, "ROOM");
        rooms.configureAvailabilityPaging(this::matchesSearch);
        rooms.onSelection = this::updateSummary;
        form.add(rooms, BorderLayout.CENTER);
        JPanel bottom = new JPanel(new BorderLayout(8, 6));
        surface(bottom, 10);
        JPanel labels = stack();
        labels.add(heading("Reservation summary", 16));
        labels.add(summary);
        alignStack(labels);
        bottom.add(labels, BorderLayout.CENTER);
        primary(confirm);
        confirm.addActionListener(e -> workspace.guarded(this::reserve));
        JPanel confirmRow = new JPanel(new BorderLayout(8, 0));
        confirmRow.add(reservationLabel("Estimate only · final total is calculated by the server."), BorderLayout.CENTER);
        confirmRow.add(confirm, BorderLayout.EAST);
        bottom.add(confirmRow, BorderLayout.SOUTH);
        form.add(bottom, BorderLayout.SOUTH);
        JScrollPane bookingScroll = new JScrollPane(form,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        bookingScroll.setBorder(null);
        bookingScroll.getVerticalScrollBar().setUnitIncrement(24);
        add(bookingScroll, BorderLayout.CENTER);
        javax.swing.event.DocumentListener changed = new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                updateSummary();
            }
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                updateSummary();
            }
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                updateSummary();
            }
        };
        in.getDocument().addDocumentListener(changed);
        out.getDocument().addDocumentListener(changed);
        count.addActionListener(e -> updateSummary());
        showGuest();
        updateSummary();
    }
    /** Keep the room list usable at the minimum window height; the entire booking
        form scrolls rather than allowing the fixed header/footer to overlap it. */
    private static final class BookingForm extends JPanel implements Scrollable {
        BookingForm() { super(new BorderLayout(8, 8)); }
        @Override public Dimension getPreferredSize() {
            BorderLayout layout = (BorderLayout) getLayout();
            Component top = layout.getLayoutComponent(BorderLayout.NORTH);
            Component bottom = layout.getLayoutComponent(BorderLayout.SOUTH);
            int h = (top == null ? 0 : top.getPreferredSize().height)
                    + (bottom == null ? 0 : bottom.getPreferredSize().height) + 300 + 2 * layout.getVgap();
            return new Dimension(660, h);
        }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) { return 24; }
        public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) { return Math.max(24, r.height - 40); }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport viewport && viewport.getHeight() >= getPreferredSize().height;
        }
    }

    private StayQuery inputs() {
        return stayQuery(in.getText(), out.getText(), String.valueOf(count.getSelectedItem()));
    }
    private boolean matchesSearch() {
        try {
            return searched != null && searched.equals(inputs());
        } catch (IllegalArgumentException|java.time.DateTimeException e) {
            return false;
        }
    }
    private void showGuest() {
        boolean isSampleGuest = guest != null && workspace.isSample("GUEST", val(guest, "customerId"));
        String label = guest == null ? "No guest selected" : val(guest, "fullName") + " · #" + val(guest, "customerId") + (isSampleGuest ? " (Sample)" : "");
        guestLabel.setText(label.codePointCount(0, label.length())> 48 ? label.substring(0, label.offsetByCodePoints(0, 45)) + "…" : label);
        guestLabel.setToolTipText("Guest: " + label + (isSampleGuest ? " · " + workspace.sampleLabel() : ""));
    }
    private void chooseGuest() {
        workspace.work(() -> workspace.collect(workspace.api::guests), people -> {
            JsonObject selected = workspace.guestPicker.pickGuest(people);
            if (selected != null) {
                guest = selected;
                showGuest();
                updateSummary();
            }
        }, false, () -> {});
    }
    void searchRooms() {
        searched = inputs();
        rooms.load(0);
        updateSummary();
    }
    private void updateSummary() {
        boolean currentSearch = matchesSearch();
        rooms.updatePager();
        searchNote.setText(searched == null ? "Search dates to load available rooms." : !currentSearch ? "Dates or guest count changed. Search again before confirming." : "Availability for " + displayDate(searched.in().toString()) + " – " + displayDate(searched.out().toString()) + " · " + searched.guests() + " guest(s). Room status may change.");
        confirm.setEnabled(false);
        summary.setText("Select a room after searching dates.");
        if (!currentSearch || !rooms.loaded || rooms.table.getSelectedRow()<0) return;
        JsonObject r = rooms.record();
        BigDecimal rate = new BigDecimal(val(r, "price"));
        summary.setText("Room " + val(r, "roomNumber") + " · " + searched.nights() + " night(s) × " + money(rate.toPlainString()) + " = " + money(rate.multiply(BigDecimal.valueOf(searched.nights())).toPlainString()));
        confirm.setEnabled(guest != null);
        if (guest == null) searchNote.setText("Select a guest before confirming the selected room.");
    }
    private void reserve() {
        if (guest == null || !matchesSearch() || !rooms.loaded) throw new IllegalArgumentException();
        JsonObject r = rooms.record();
        StayQuery q = searched;
        var input = new HotelApi.BookingInput(Long.parseLong(val(r, "roomId")), Long.parseLong(val(guest, "customerId")), q.in().toString(), q.out().toString(), q.guests());
        if (!workspace.confirm("Confirm reservation for " + val(guest, "fullName") + ", room " + val(r, "roomNumber") + "?\n" + summary.getText() + "\nThe server will validate availability and calculate the final amount.")) return;
        workspace.invalidate(rooms);
        searched = null;
        updateSummary();
        workspace.work(() -> workspace.api.createBooking(input), result -> {
            JOptionPane.showMessageDialog(workspace, "Reservation #" + val(result, "bookingId") + " confirmed.\nServer total: " + money(val(result, "totalAmount")), "Reservation confirmed", JOptionPane.INFORMATION_MESSAGE);
            workspace.showPage("Reservations");
        }, true, () -> {});
    }
}
