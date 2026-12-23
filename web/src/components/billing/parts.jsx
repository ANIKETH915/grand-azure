import { AlertCircle, ChevronLeft, ChevronRight, RefreshCw } from "lucide-react";
import { label, money } from "../../services/apiClient.js";
import { BookingChip, PaymentChip, folioAsBooking } from "../frontdesk/parts.jsx";

export const PAYMENT_METHODS = ["CASH", "UPI", "CREDIT_CARD", "DEBIT_CARD", "NET_BANKING"];
export const methodName = (m) => (m === "UPI" ? "UPI" : label(m));
export const rupees = (v) => money(Number(v));
export const known = (v) => v !== null && v !== undefined;
export const invoiceNumber = (f) => f.invoice_number || `GA-${String(f.invoice_id).padStart(8, "0")}`;

/** What is still owed, in words and with the right sign. */
export function balanceOf(bill) {
  if (!bill || !known(bill.due)) return null;
  const due = Number(bill.due);
  return { due, title: due < 0 ? "To give back" : "Outstanding balance", amount: rupees(Math.abs(due)), clear: due === 0 };
}

/** A cancelled booking has nothing to pay, so its payment state would only mislead. */
export function BillChips({ folio, today, short = false }) {
  const cancelled = folio.booking_status === "CANCELLED";
  return (
    <span className="fd-chips">
      {(!short || cancelled) && <BookingChip booking={folioAsBooking(folio)} today={today} />}
      {(!cancelled || folio.payment_status !== "PENDING") && <PaymentChip status={folio.payment_status} />}
    </span>
  );
}

/** Money lines: name on the left, figure on the right. */
export function Figures({ rows, className = "" }) {
  return (
    <dl className={("bl-figures " + className).trim()}>
      {rows
        .filter((r) => r && known(r[1]))
        .map(([name, value, tone]) => (
          <div key={name} className={tone ? "is-" + tone : undefined}>
            <dt>{name}</dt>
            <dd>{value}</dd>
          </div>
        ))}
    </dl>
  );
}

export const billFigures = (bill) => [
  ["Charges", known(bill.subtotal) ? rupees(bill.subtotal) : null],
  Number(bill.discount) > 0 && ["Discount", money(-Number(bill.discount))],
  ["Tax", known(bill.tax) ? rupees(bill.tax) : null],
  ["Total payable", known(bill.total) ? rupees(bill.total) : null, "total"],
  ["Payments received", known(bill.received) ? rupees(bill.received) : null],
  Number(bill.refunded) > 0 && ["Refunded", rupees(bill.refunded)],
];

export function Problem({ children, onRetry }) {
  return (
    <div className="ws-problem" role="alert">
      <AlertCircle size={18} aria-hidden="true" />
      <span>{children}</span>
      {onRetry && (
        <button type="button" className="gx-btn gx-outline" onClick={onRetry}>
          <RefreshCw size={15} aria-hidden="true" /> Try again
        </button>
      )}
    </div>
  );
}

export function Skeleton({ what, lines = 5 }) {
  return (
    <div className="ws-loading" role="status">
      <span className="sr-only">Loading {what}</span>
      {Array.from({ length: lines }, (_, i) => (
        <i key={i} />
      ))}
    </div>
  );
}

export function PageTurner({ history, noun }) {
  const { offset, pageSize, total, loading, setOffset } = history;
  const count = history.rows?.length || 0;
  const pages = Math.max(1, Math.ceil((total || 0) / pageSize));
  return (
    <nav className="gs-pager" aria-label={"Pages of " + noun}>
      <span role="status">{loading ? "Loading…" : count ? `${offset + 1}–${offset + count} of ${total} ${noun}` : `No ${noun}`}</span>
      {(pages > 1 || offset > 0) && (
        <span>
          <button type="button" className="icon-button" aria-label="Previous page" disabled={!offset || loading} onClick={() => setOffset((v) => Math.max(0, v - pageSize))}>
            <ChevronLeft size={18} aria-hidden="true" />
          </button>
          <b>
            {offset / pageSize + 1} of {pages}
          </b>
          <button type="button" className="icon-button" aria-label="Next page" disabled={offset + count >= total || loading} onClick={() => setOffset((v) => v + pageSize)}>
            <ChevronRight size={18} aria-hidden="true" />
          </button>
        </span>
      )}
    </nav>
  );
}
