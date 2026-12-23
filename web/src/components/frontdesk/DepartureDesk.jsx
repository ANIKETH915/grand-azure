import { AlertTriangle, CalendarClock, CircleCheck, DoorOpen, LogOut, ReceiptText } from "lucide-react";
import { money } from "../../services/apiClient.js";
import { formatDate, formatStay, nightsText } from "../../utils/displayDate.js";
import { SampleBadge } from "../staff/WorkspaceUI.jsx";
import { BookingActions, isPaid } from "./BookingActions.jsx";
import { BillFacts } from "./BillFacts.jsx";
import { DetailPane, dueText, Empty, Facts, guestsText, PaymentChip, pickWithArrows, Progress } from "./parts.jsx";

/** The middle step says only what the server's own bill says. */
function settlement({ bill, loading, error }) {
  if (loading) return { note: "Checking the bill", state: "now", icon: ReceiptText };
  if (error || !bill) return { note: "Bill not available", state: "now", icon: ReceiptText };
  if (bill.status === "NOT_OPEN") return { note: "Bill not opened", state: "now", icon: ReceiptText };
  if (!isPaid(bill)) {
    return { note: bill.due == null ? "Not settled" : `${money(Number(bill.due))} left to pay`, state: "warn", icon: AlertTriangle };
  }
  if (!bill.invoice_id) return { note: "Paid, invoice not issued", state: "warn", icon: ReceiptText };
  return { note: "Paid and invoiced", state: "done" };
}

/** Leaving: who is due out on the left, one guest's way out on the right. */
export function DepartureDesk({ desk, view }) {
  const { names, today, setDetail } = desk;
  const { rows, shown, picked, filtered, roomName, roomType, openDetails, bill } = view;

  if (!rows.length) {
    return <Empty icon={DoorOpen} title={filtered ? "No departures match. Try a different name or room." : "Nobody else is due to leave."} />;
  }
  const groups = [
    ["To settle", rows.filter((b) => b.paymentStatus !== "PAID")],
    ["Paid", rows.filter((b) => b.paymentStatus === "PAID")],
  ].filter(([, list]) => list.length);
  const settled = settlement(bill);

  return (
    <div className="fd-leave">
      <section className="fd-queue fd-scroll" aria-label="Guests due to leave" onKeyDown={pickWithArrows}>
        {groups.map(([title, list]) => (
          <div key={title}>
            <h3>
              {title} <span>{list.length}</span>
            </h3>
            <ul>
              {list.map((b) => {
                const paid = b.paymentStatus === "PAID";
                return (
                  <li key={b.bookingId}>
                    <button
                      type="button"
                      data-pick={b.bookingId}
                      className={"fd-ticket " + (paid ? "is-good" : "is-warn") + (b === shown ? " is-on" : "")}
                      aria-pressed={b === shown}
                      onClick={() => setDetail(b.bookingId)}
                    >
                      <span>
                        <strong>{names.guest(b.customerId)}</strong>
                        <span>{roomName(b)}</span>
                        <small className={b.checkOut < today ? "is-late" : ""}>{dueText(b, today)}</small>
                      </span>
                      {paid ? <CircleCheck size={19} aria-hidden="true" /> : <AlertTriangle size={19} aria-hidden="true" />}
                    </button>
                  </li>
                );
              })}
            </ul>
          </div>
        ))}
      </section>

      <DetailPane open={picked} name="Selected departure" stamp={shown.bookingId} onClose={() => setDetail(null)}>
        <article className="fd-card fd-exit">
          <header>
            <h2>{names.guest(shown.customerId)}</h2>
            <p>
              {[roomName(shown), roomType(shown)].filter(Boolean).join(", ")} <SampleBadge kind="bookings" id={shown.bookingId} />
            </p>
          </header>
          <Progress
            label="Departure progress"
            steps={[
              shown.checkOut < today
                ? { title: "Due to leave", note: `Was due out ${formatDate(shown.checkOut)}`, state: "warn", icon: CalendarClock }
                : { title: "Due to leave", note: "Today", state: "done" },
              { title: "Bill settled", ...settled },
              { title: "Checked out", note: "Not yet", state: settled.state === "done" ? "now" : "next", icon: LogOut },
            ]}
          />
          <div className="fd-exit-grid">
            <section>
              <h3>Stay</h3>
              <Facts
                rows={[
                  ["Booking", `#${shown.bookingId}`],
                  ["Dates", formatStay(shown.checkIn, shown.checkOut)],
                  ["Nights", nightsText(shown.checkIn, shown.checkOut)],
                  ["Guests", guestsText(shown.guestCount)],
                  ["Room total", money(shown.totalAmount)],
                  ["Payment", <PaymentChip status={shown.paymentStatus} />],
                ]}
              />
            </section>
            <section>
              <h3>Bill</h3>
              <BillFacts state={bill} />
            </section>
            <section className="fd-exit-actions">
              <h3>Next</h3>
              <BookingActions desk={desk} booking={shown} bill={bill.bill} onDetails={openDetails} stacked />
            </section>
          </div>
        </article>
      </DetailPane>
    </div>
  );
}
