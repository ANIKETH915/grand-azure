import { AlertCircle } from "lucide-react";
import { money } from "../../services/apiClient.js";
import { Facts } from "./parts.jsx";

/** The figures of a guest's live bill, exactly as the server worked them out. */
export function BillFacts({ state, short = false }) {
  const { bill, loading, error, reload } = state;
  if (loading) return <p className="fd-billnote" role="status"><i className="ws-shimmer" /><span className="sr-only">Loading the bill</span></p>;
  if (error) {
    return (
      <p className="fd-billnote is-error" role="alert">
        <AlertCircle size={16} aria-hidden="true" /> <span>Bill: {error}</span>
        <button type="button" className="gx-link" onClick={reload}>
          Try again
        </button>
      </p>
    );
  }
  if (!bill) return null;
  if (bill.status === "NOT_OPEN") return <p className="fd-billnote">No bill has been opened for this stay yet.</p>;
  const n = (v) => (v === null || v === undefined ? null : money(Number(v)));
  const due = bill.due === null || bill.due === undefined ? null : Number(bill.due);
  return (
    <Facts
      rows={[
        !short && ["Charges", n(bill.subtotal)],
        !short && Number(bill.discount) > 0 && ["Discount", money(-Number(bill.discount))],
        !short && ["Tax", n(bill.tax)],
        ["Bill total", n(bill.total)],
        ["Received", n(bill.received)],
        !short && Number(bill.refunded) > 0 && ["Refunded", n(bill.refunded)],
        due !== null && [due < 0 ? "To give back" : "Left to pay", money(Math.abs(due)), due === 0 ? "clear" : "due"],
        bill.invoice_number && ["Invoice", bill.invoice_number],
      ]}
    />
  );
}
