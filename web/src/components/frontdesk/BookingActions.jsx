import { Link } from "react-router-dom";
import { CalendarCog, Check, DoorOpen, FileText, LogOut, ReceiptText, XCircle } from "lucide-react";

/** Paid only when the server says nothing is left; a missing figure is never read as zero. */
export const isPaid = (bill) => bill.due !== null && bill.due !== undefined && Number(bill.due) <= 0;

/**
 * Why the server would refuse a check-out, if we already know.
 * Once a bill is open, a stay can only end after its final invoice is issued.
 */
export function checkoutBlock(bill) {
  if (bill?.status !== "OPEN") return "";
  return isPaid(bill)
    ? "The bill is paid. Issue its invoice before check-out."
    : "Settle the bill and issue the invoice before check-out.";
}

/** Every operation the booking allows today, with the next one first. */
export function BookingActions({ desk, booking, bill, onDetails, stacked = false }) {
  const { m, today, action, startEdit, canCheckIn, canCheckOut, canModify, canCancel } = desk;
  const leaving = canCheckOut(booking, bill);
  const early = booking.bookingStatus === "CHECKED_IN" && booking.checkOut > today && !leaving;
  const blocked = leaving ? checkoutBlock(bill) : "";
  const missed = booking.bookingStatus === "CONFIRMED" && booking.checkIn < today;
  const openBill = (
    <Link key="bill" to={"/staff/billing?booking=" + booking.bookingId} className={"gx-btn " + (blocked ? "gx-gold" : "gx-outline")}>
      <ReceiptText size={16} aria-hidden="true" /> Open bill
    </Link>
  );

  return (
    <div className={"fd-actions" + (stacked ? " is-stacked" : "")}>
      {missed && (
        <p className="fd-reason">
          {canCheckIn(booking)
            ? "This guest is late. They can still check in, with the same dates and price."
            : "The booked stay has already ended. Cancel this booking and make a new one."}
        </p>
      )}
      {blocked && <p className="fd-reason" id={"why-" + booking.bookingId}>{blocked}</p>}
      <div className="fd-actions-main">
        {blocked && openBill}
        {canCheckIn(booking) && (
          <button type="button" className="gx-btn gx-gold" disabled={m.busy} onClick={() => action(booking, "check-in")}>
            <Check size={17} aria-hidden="true" /> Check in
          </button>
        )}
        {leaving && (
          <button
            type="button"
            className={"gx-btn " + (blocked ? "gx-outline" : "gx-gold")}
            disabled={m.busy || Boolean(blocked)}
            aria-describedby={blocked ? "why-" + booking.bookingId : undefined}
            onClick={() => action(booking, "check-out")}
          >
            <LogOut size={16} aria-hidden="true" /> Check out
          </button>
        )}
        {!blocked && openBill}
        {onDetails && (
          <button type="button" className="gx-btn gx-outline" onClick={() => onDetails(booking.bookingId)}>
            <FileText size={16} aria-hidden="true" /> Details
          </button>
        )}
      </div>
      {(early || canModify(booking) || canCancel(booking)) && (
        <div className="fd-actions-more">
          {early && (
            <Link className="gx-link" to={"/staff/billing?booking=" + booking.bookingId}>
              <DoorOpen size={16} aria-hidden="true" /> Leaving early
            </Link>
          )}
          {canModify(booking) && (
            <button type="button" className="gx-link" disabled={m.busy} onClick={() => startEdit(booking)}>
              <CalendarCog size={16} aria-hidden="true" /> Change dates
            </button>
          )}
          {canCancel(booking) && (
            <button type="button" className="gx-link is-danger" disabled={m.busy} onClick={() => action(booking, "cancel")}>
              <XCircle size={16} aria-hidden="true" /> Cancel booking
            </button>
          )}
        </div>
      )}
    </div>
  );
}
