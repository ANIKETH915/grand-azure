import { useState } from "react";
import { Dialog } from "../ui/Dialog.jsx";
import { ConfirmDialog, Feedback, Field } from "../staff/WorkspaceUI.jsx";
import { rupees } from "../billing/parts.jsx";

/** One amount and one reason, asked about once more before anything is sent. */
function AmountDialog({ desk, title, note, amount, amountLabel, max, hint, action, save, question, onClose }) {
  const [form, setForm] = useState(null);
  const [value, setValue] = useState(amount);
  const [reason, setReason] = useState("");
  return (
    <>
      <Dialog variant="sheet" title={title} note={note} busy={desk.busy} onClose={onClose}>
        <form
          onSubmit={(e) => {
            e.preventDefault();
            setForm({ amount: value, reason: reason.trim() });
          }}
        >
          <Feedback m={{ error: form ? "" : desk.error }} />
          <Field title={amountLabel}>
            <input type="number" inputMode="decimal" step="0.01" min={action === "discount" ? "0" : "0.01"} max={max} required value={value} onChange={(e) => setValue(e.target.value)} />
          </Field>
          {hint && <p className="rm-note">{hint}</p>}
          <Field title="Reason">
            <input required maxLength={240} pattern=".*\S.*" title="Say why" value={reason} onChange={(e) => setReason(e.target.value)} />
          </Field>
          <div className="ga-actions">
            <button className="gx-btn gx-gold" disabled={desk.busy}>
              Continue
            </button>
            <button type="button" className="gx-btn gx-outline" disabled={desk.busy} onClick={onClose}>
              Cancel
            </button>
          </div>
        </form>
      </Dialog>
      <ConfirmDialog
        dialog={form && question(form)}
        busy={desk.busy}
        onCancel={() => setForm(null)}
        onConfirm={() => save(form).then((saved) => (saved ? onClose() : setForm(null)))}
      />
    </>
  );
}

export function DiscountDialog({ id, bill, desk, onClose }) {
  return (
    <AmountDialog
      desk={desk}
      action="discount"
      title={Number(bill.discount) > 0 ? "Change discount" : "Give a discount"}
      note={`${bill.guest}, booking #${id}`}
      amount={String(bill.discount ?? 0)}
      amountLabel="Discount on the whole bill (₹)"
      hint="This replaces any discount already given. Enter 0 to remove it."
      question={(f) => ({ title: "Apply this discount?", message: `${bill.guest}'s bill will have ${rupees(f.amount)} off before tax.`, confirmLabel: "Apply discount" })}
      save={(f) => desk.run("discount", { bookingId: id, ...f }, "Discount applied.", "discount")}
      onClose={onClose}
    />
  );
}

export function RefundDialog({ payment, desk, onClose }) {
  const left = (Math.round(Number(payment.amount) * 100) - Math.round(Number(payment.refunded) * 100)) / 100;
  return (
    <AmountDialog
      desk={desk}
      action="refund"
      title="Record a refund"
      note={`Receipt #${payment.payment_id}, ${rupees(payment.amount)}`}
      amount=""
      amountLabel="Amount given back (₹)"
      max={left}
      hint={`Up to ${rupees(left)} of this payment can be given back.`}
      question={(f) => ({ title: "Record this refund?", message: `This records that ${rupees(f.amount)} was given back. It can't be undone.`, confirmLabel: "Record refund", danger: true })}
      save={(f) => desk.run("refund", { paymentId: String(payment.payment_id), ...f }, "Refund recorded.", "refund")}
      onClose={onClose}
    />
  );
}
