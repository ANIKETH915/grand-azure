import { useEffect, useState } from "react";
import { BookOpen } from "lucide-react";
import { money } from "../../services/apiClient.js";
import { formatStay, nightsText } from "../../utils/displayDate.js";
import { SampleBadge } from "../staff/WorkspaceUI.jsx";
import { BookingActions } from "./BookingActions.jsx";
import { BillFacts } from "./BillFacts.jsx";
import { BookingChip, DetailPane, Empty, Facts, guestsText, Paper, PaymentChip, pickWithArrows } from "./parts.jsx";

const STEP = 60;

/** All bookings: a running ledger on the left, the chosen booking's registration paper on the right. */
export function ReservationLedger({ desk, view }) {
  const { names, today, detail, setDetail } = desk;
  const { rows, shown, picked, filtered, roomName, roomType, openDetails, bill } = view;
  const [limit, setLimit] = useState(STEP);
  const at = shown ? rows.indexOf(shown) : 0;
  const count = Math.max(limit, at + 1);

  // A booking opened from a link can be far down the list.
  useEffect(() => {
    if (detail) document.querySelector(`[data-pick="${detail}"]`)?.scrollIntoView({ block: "nearest" });
  }, [detail]);

  if (!rows.length) {
    return (
      <Empty icon={BookOpen} title={filtered ? "No bookings match. Try a different name or date." : "No bookings yet. Use New booking to add the first one."} />
    );
  }

  return (
    <div className="fd-split">
      <section className="fd-ledger" aria-label="Bookings">
        <ul className="fd-scroll" onKeyDown={pickWithArrows}>
          {rows.slice(0, count).map((b) => (
            <li key={b.bookingId}>
              <button
                type="button"
                data-pick={b.bookingId}
                className={"fd-entry" + (shown === b ? " is-on" : "")}
                aria-pressed={shown === b}
                onClick={() => setDetail(b.bookingId)}
              >
                <strong>{names.guest(b.customerId)}</strong>
                <span className="fd-entry-ref">#{b.bookingId}</span>
                <span className="fd-entry-sub">
                  {roomName(b)}
                  {roomType(b) && `, ${roomType(b)}`}
                </span>
                <span className="fd-entry-date">{formatStay(b.checkIn, b.checkOut)}</span>
                <span className="fd-chips">
                  <BookingChip booking={b} today={today} />
                  <PaymentChip status={b.paymentStatus} />
                  <SampleBadge kind="bookings" id={b.bookingId} />
                </span>
              </button>
            </li>
          ))}
          {rows.length > count && (
            <li className="fd-more">
              <button type="button" className="gx-link" onClick={() => setLimit(count + STEP)}>
                Show more ({rows.length - count} left)
              </button>
            </li>
          )}
        </ul>
      </section>

      <DetailPane open={picked} name="Selected booking" stamp={shown.bookingId} onClose={() => setDetail(null)}>
        <Paper title={names.guest(shown.customerId)} reference={`Booking #${shown.bookingId}`}>
          <div className="fd-paper-top">
            <div>
              <b>{roomName(shown)}</b>
              <small>{roomType(shown)}</small>
            </div>
            <div>
              <b className="fd-amount">{money(shown.totalAmount)}</b>
              <small>Room total</small>
            </div>
          </div>
          <div className="fd-chips">
            <BookingChip booking={shown} today={today} />
            <PaymentChip status={shown.paymentStatus} />
          </div>
          <Facts
            rows={[
              ["Stay", formatStay(shown.checkIn, shown.checkOut)],
              ["Nights", nightsText(shown.checkIn, shown.checkOut)],
              ["Guests", guestsText(shown.guestCount)],
              shown.nightlyRate != null && ["Rate per night", money(shown.nightlyRate)],
            ]}
          />
          <BillFacts state={bill} short />
          <BookingActions desk={desk} booking={shown} bill={bill.bill} onDetails={openDetails} />
        </Paper>
      </DetailPane>
    </div>
  );
}
