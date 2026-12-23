import { money, label } from "../../services/apiClient.js";
import { formatDate, nightsText, weekday } from "../../utils/displayDate.js";
import { formatTime } from "../../utils/auditTime.js";
import { Dialog } from "../ui/Dialog.jsx";
import { SampleBadge } from "../staff/WorkspaceUI.jsx";
import { BookingActions } from "./BookingActions.jsx";
import { BillFacts } from "./BillFacts.jsx";
import { BookingChip, Facts, guestsText, PaymentChip } from "./parts.jsx";

/** Everything the system holds about one booking. */
export function BookingDetails({ desk, booking, room, bill, onClose }) {
  const { names, today } = desk;
  const guest = names.contact(booking.customerId);
  const day = (d) => `${weekday(d)}, ${formatDate(d)}`;
  return (
    <Dialog variant="sheet" title={names.guest(booking.customerId)} note={`Booking #${booking.bookingId}`} onClose={onClose}>
      <div className="fd-chips">
        <BookingChip booking={booking} today={today} />
        <PaymentChip status={booking.paymentStatus} />
        <SampleBadge kind="bookings" id={booking.bookingId} />
      </div>
      <section className="fd-section">
        <h3>Stay</h3>
        <Facts
          rows={[
            ["Arrives", day(booking.checkIn)],
            ["Leaves", day(booking.checkOut)],
            booking.actualCheckIn && ["Checked in", formatTime(booking.actualCheckIn)],
            booking.actualCheckOut && ["Checked out", formatTime(booking.actualCheckOut)],
            ["Nights", nightsText(booking.checkIn, booking.checkOut)],
            ["Guests", guestsText(booking.guestCount)],
          ]}
        />
      </section>
      <section className="fd-section">
        <h3>Room</h3>
        <Facts
          rows={[
            ["Room", room ? room.roomNumber : names.room(booking.roomId)],
            room && ["Type", label(room.roomType)],
            room && ["Floor", room.floor],
            room && ["Sleeps", room.capacity],
          ]}
        />
      </section>
      {guest && (
        <section className="fd-section">
          <h3>Guest</h3>
          <Facts
            rows={[
              ["Phone", guest.phone || "Not given"],
              ["Email", guest.email || "Not given"],
              ["Address", guest.address],
            ]}
          />
        </section>
      )}
      <section className="fd-section">
        <h3>Money</h3>
        <Facts
          rows={[
            booking.nightlyRate != null && ["Rate per night", money(booking.nightlyRate)],
            ["Room total", money(booking.totalAmount), "strong"],
          ]}
        />
        <BillFacts state={bill} />
      </section>
      <BookingActions desk={desk} booking={booking} bill={bill.bill} />
    </Dialog>
  );
}
