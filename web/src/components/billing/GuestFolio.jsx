import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { ArrowLeft, Banknote, CircleCheckBig, Download, FileCheck2, FileText, LogOut, Plus, ReceiptText, Undo2 } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { label, money, newUuid } from "../../services/apiClient.js";
import { formatDate, formatStay, nightsText, readableLine } from "../../utils/displayDate.js";
import { formatTime, parseTime } from "../../utils/auditTime.js";
import { ArchEmblem } from "../workspace/WorkspaceSidebar.jsx";
import { SampleBadge } from "../staff/WorkspaceUI.jsx";
import { Empty } from "../frontdesk/parts.jsx";
import { GuestMonogram } from "../guests/parts.jsx";
import { RoomPlaque } from "../rooms/parts.jsx";
import { SearchBox } from "./SearchBox.jsx";
import { BillChips, Figures, PAYMENT_METHODS, Problem, Skeleton, balanceOf, billFigures, invoiceNumber, known, methodName, rupees } from "./parts.jsx";

/** Whose bill? The newest bookings, or whatever the search finds. */
export function BillPicker({ today, onOpen }) {
  const { call } = useSession();
  const [query, setQuery] = useState("");
  const [again, setAgain] = useState(0);
  const [found, setFound] = useState({ rows: null, error: "" });
  useEffect(() => {
    const c = new AbortController();
    const q = query.trim();
    call(`/operations/folios?limit=25&offset=0${q ? "&q=" + encodeURIComponent(q) : ""}`, { signal: c.signal })
      .then((rows) => setFound({ rows, error: "" }))
      .catch((e) => !c.signal.aborted && setFound({ rows: null, error: e.message }));
    return () => c.abort();
  }, [call, query, again]);

  return (
    <section className="bl-picker" aria-labelledby="bl-pick">
      <h2 id="bl-pick">Whose bill?</h2>
      <SearchBox value={query} onChange={setQuery} name="Find a booking" hint="Guest, phone, room or booking number" />
      {found.error && <Problem onRetry={() => setAgain((n) => n + 1)}>{found.error}</Problem>}
      {!found.rows && !found.error && <Skeleton what="bookings" />}
      {found.rows?.length === 0 && <p className="bl-quiet">No bookings match.</p>}
      <ul>
        {found.rows?.map((f) => (
          <li key={f.booking_id}>
            <button type="button" className="rm-row" onClick={() => onOpen(f.booking_id)}>
              <RoomPlaque number={f.room_number} />
              <span>
                <strong>{f.guest}</strong>
                <small>
                  #{f.booking_id}, {formatStay(f.check_in, f.check_out)}
                </small>
              </span>
              <BillChips folio={f} today={today} />
            </button>
          </li>
        ))}
      </ul>
      {found.rows?.length === 25 && <p className="bl-quiet">These are the newest 25. Search to find any other booking.</p>}
    </section>
  );
}

function GuestStrip({ id, bill, stay, today, onLeave }) {
  const { isSample } = useSession();
  const from = bill.check_in || stay?.check_in;
  const to = bill.check_out || stay?.check_out;
  const kind = isSample("invoices", bill.invoice_id) ? "invoices" : isSample("folios", id) ? "folios" : "bookings";
  return (
    <header className="bl-strip">
      <GuestMonogram name={bill.guest} />
      <div>
        <h2>
          {bill.guest} <SampleBadge kind={kind} id={kind === "invoices" ? bill.invoice_id : id} />
        </h2>
        <p>
          <Link className="gx-link" to={"/staff/front-desk?booking=" + id}>
            Booking #{id}
          </Link>
          <span>Room {bill.room || stay?.room_number || "not known"}</span>
          {from && (
            <span>
              {formatStay(from, to)}, {nightsText(from, to)}
            </span>
          )}
        </p>
      </div>
      {stay && <BillChips folio={stay} today={today} />}
      <button type="button" className="gx-link" onClick={onLeave}>
        <ArrowLeft size={17} aria-hidden="true" /> Another bill
      </button>
    </header>
  );
}

function FolioLine({ line }) {
  const discount = Number(line.discount);
  return (
    <li>
      <span>
        <b>{readableLine(line.description)}</b>
        <small>
          {rupees(line.gross)}
          {discount > 0 && `, less ${money(discount)} discount`}, plus {Number(line.tax_pct)}% tax {rupees(line.tax)}
        </small>
      </span>
      <b>{rupees(line.total)}</b>
    </li>
  );
}

/** Only what the server has dated: each payment, and the invoice. */
function Journey({ payments, bill, onRefund }) {
  const events = [
    ...payments.map((p) => ({
      key: p.payment_id,
      at: p.payment_date,
      icon: Banknote,
      title: `${rupees(p.amount)} by ${methodName(p.payment_method)}`,
      note: (
        <>
          Receipt #{p.payment_id} <SampleBadge kind="payments" id={p.payment_id} />
          {p.transaction_id && <span className="bl-ref">{p.transaction_id}</span>}
        </>
      ),
      refunded: Number(p.refunded) > 0 && rupees(p.refunded),
      payment: p,
    })),
    bill.issued_at && { key: "invoice", at: bill.issued_at, icon: FileCheck2, title: "Invoice issued", note: invoiceNumber(bill), done: true },
  ]
    .filter(Boolean)
    .sort((a, b) => parseTime(a.at) - parseTime(b.at));
  return (
    <section className="bl-journey" aria-labelledby="bl-journey">
      <h3 id="bl-journey">Payments and invoice</h3>
      {events.length ? (
        <ol>
          {events.map(({ key, at, icon: Icon, title, note, refunded, payment, done }) => (
            <li key={key} className={done ? "is-done" : undefined}>
              <time>{formatTime(at)}</time>
              <span className="bl-dot" aria-hidden="true">
                <Icon size={15} />
              </span>
              <div>
                <b>{title}</b>
                <small>{note}</small>
                {refunded && (
                  <small className="bl-refund">
                    <Undo2 size={14} aria-hidden="true" /> {refunded} of this was given back
                  </small>
                )}
                {onRefund && payment && Number(payment.refunded) < Number(payment.amount) && (
                  <button type="button" className="gx-link" onClick={() => onRefund(payment)}>
                    Record a refund
                  </button>
                )}
              </div>
            </li>
          ))}
        </ol>
      ) : (
        <p className="bl-quiet">No payments yet.</p>
      )}
    </section>
  );
}

function PaymentForm({ id, bill, desk }) {
  const { isDemo } = useSession();
  const due = Number(bill.due);
  // A new balance starts a new form, with a fresh amount and receipt number.
  return (
    <form
      key={due}
      className="bl-pay"
      onSubmit={(e) => {
        e.preventDefault();
        const f = new FormData(e.currentTarget);
        const method = f.get("method");
        const amount = f.get("amount");
        desk.confirm({
          title: "Record payment?",
          message: `${rupees(amount)} from ${bill.guest}, paid by ${method === "UPI" ? "UPI" : label(method).toLowerCase()}.${isDemo ? " This is a demo, no real money moves." : ""}`,
          confirmLabel: "Record payment",
          action: "payment",
          body: { bookingId: id, method, amount, reference: f.get("reference").trim() },
          done: `${rupees(amount)} recorded.`,
        });
      }}
    >
      <label className="bl-amount">
        <span>Payment amount</span>
        <span>
          <i aria-hidden="true">₹</i>
          <input name="amount" type="number" inputMode="decimal" step="0.01" min="0.01" max={due} defaultValue={String(bill.due)} required aria-label="Payment amount in rupees" />
        </span>
      </label>
      <fieldset>
        <legend>Paid by</legend>
        {PAYMENT_METHODS.map((m) => (
          <label key={m}>
            <input type="radio" name="method" value={m} defaultChecked={m === "CASH"} />
            {methodName(m)}
          </label>
        ))}
      </fieldset>
      <label className="gx-field">
        <span>Receipt or transaction number</span>
        <input name="reference" defaultValue={"GA-" + newUuid()} maxLength={100} pattern=".*\S.*" title="Enter a number" required />
      </label>
      <button className="gx-btn gx-gold" disabled={desk.busy}>
        <Banknote size={18} aria-hidden="true" /> {desk.busy ? "Saving…" : "Record payment"}
      </button>
      {isDemo && <p className="bl-quiet">Demo: no real money moves.</p>}
    </form>
  );
}

/** Why the server would refuse the invoice, if we already know. */
function invoiceBlock(bill, stay, admin) {
  if (Number(bill.due) !== 0) return Number(bill.due) > 0 ? "Take the full payment before issuing the invoice." : `Extra money was paid. ${admin ? "Record" : "An administrator has to record"} the refund first.`;
  if (stay && stay.booking_status !== "CHECKED_IN") return "The invoice can be issued once the guest has checked in.";
  return "";
}

function SettlementTerminal({ id, folio, today, desk, onInvoice, onDownload }) {
  const { bill, stay } = folio;
  const balance = balanceOf(bill);
  const issued = bill.status === "ISSUED";
  const total = Number(bill.total);
  const kept = Number(bill.received) - Number(bill.refunded || 0);
  const share = total > 0 ? Math.min(100, Math.max(0, (kept / total) * 100)) : 100;
  // Never round an unpaid bill up to 100.
  const percent = share < 100 ? Math.floor(share) : 100;
  const early = !issued && stay?.booking_status === "CHECKED_IN" && stay.check_out > today;
  const block = issued ? "" : invoiceBlock(bill, stay, desk.admin);

  return (
    <aside className="bl-terminal" aria-label="Settlement">
      <div className="bl-balance">
        <p>{balance.title}</p>
        <strong>{balance.amount}</strong>
        <dl>
          <div>
            <dt>Total payable</dt>
            <dd>{rupees(bill.total)}</dd>
          </div>
          <div>
            <dt>Paid</dt>
            <dd>{rupees(kept)}</dd>
          </div>
        </dl>
        <span className="bl-progress" role="progressbar" aria-label="Part of the bill paid" aria-valuemin={0} aria-valuemax={100} aria-valuenow={percent}>
          <i style={{ width: share + "%" }} />
        </span>
        <small>{percent}% paid</small>
      </div>
      <div className="bl-desk">
        {desk.error && desk.at === "payment" && <Problem>{desk.error}</Problem>}
        {!issued && balance.due > 0 && <PaymentForm id={id} bill={bill} desk={desk} />}
        {balance.due === 0 && (
          <p className="bl-settled">
            <CircleCheckBig size={20} aria-hidden="true" /> {issued ? "Settled and closed" : "Nothing left to pay"}
          </p>
        )}
        {issued ? (
          <>
            <button type="button" className="gx-btn gx-gold" onClick={() => onInvoice(id, invoiceNumber(bill))}>
              <FileText size={17} aria-hidden="true" /> View and print invoice
            </button>
            {stay?.booking_status === "CHECKED_IN" && (
              <Link className="gx-btn gx-outline" to={"/staff/front-desk?booking=" + id}>
                <LogOut size={17} aria-hidden="true" /> Go to check-out
              </Link>
            )}
            <button type="button" className="gx-btn gx-outline" disabled={desk.busy} onClick={() => onDownload(id)}>
              <Download size={17} aria-hidden="true" /> Download PDF
            </button>
          </>
        ) : (
          <>
            <button
              type="button"
              className={"gx-btn " + (block ? "gx-outline" : "gx-gold")}
              disabled={desk.busy || Boolean(block)}
              aria-describedby={block ? "bl-why" : undefined}
              onClick={() =>
                desk.confirm({
                  title: early ? "Is this guest leaving early?" : "Issue the invoice?",
                  message:
                    (early ? `They are booked until ${formatDate(stay.check_out)}, and the bill covers the whole booking. ` : "") +
                    "Check the charges first. Once the invoice is issued, nobody can change this bill.",
                  confirmLabel: "Issue invoice",
                  action: "finalize",
                  body: { bookingId: id, ...(early && { earlyDeparture: "true" }) },
                  done: "Invoice issued. The guest can be checked out now.",
                })
              }
            >
              <FileCheck2 size={17} aria-hidden="true" /> {early ? "Issue early departure invoice" : "Issue invoice"}
            </button>
            {block && (
              <p className="bl-quiet" id="bl-why">
                {block}
              </p>
            )}
            {early && !block && <p className="bl-quiet">This guest is booked until {formatDate(stay.check_out)}. Issue the invoice only if they leave now.</p>}
          </>
        )}
      </div>
    </aside>
  );
}

function StartBill({ id, bill, stay, desk }) {
  const cancelled = bill.status === "CANCELLED";
  const allowed = !cancelled && (!stay || ["CONFIRMED", "CHECKED_IN"].includes(stay.booking_status));
  return (
    <section className="bl-paper bl-start">
      <ArchEmblem />
      <h3>{cancelled ? "Nothing to bill" : "No bill yet"}</h3>
      {cancelled ? <p>This booking was cancelled.</p> : <p>The room comes to {rupees(bill.room_amount)} before tax.</p>}
      {allowed && (
        <button type="button" className="gx-btn gx-gold" disabled={desk.busy} onClick={() => desk.run("open-folio", { bookingId: id }, "Bill started.")}>
          <ReceiptText size={17} aria-hidden="true" /> {desk.busy ? "Starting…" : "Start the bill"}
        </button>
      )}
      {!allowed && !cancelled && <p className="bl-quiet">The guest has left, so a bill can no longer be started.</p>}
    </section>
  );
}

export function GuestFolio({ id, state, today, desk, onLeave, onInvoice, onDownload, onAddCharge, onDiscount, onRefund }) {
  const { data, error, reload, loading } = state;
  if (!data?.bill) {
    return (
      <>
        <button type="button" className="gs-back" onClick={onLeave}>
          <ArrowLeft size={17} aria-hidden="true" /> Another bill
        </button>
        {error ? <Problem onRetry={reload}>{error}</Problem> : data ? <Empty icon={ReceiptText} title={`Booking #${id} could not be found.`} /> : <Skeleton what="the bill" lines={6} />}
      </>
    );
  }
  const { bill, lines, payments, stay } = data;
  const issued = bill.status === "ISSUED";
  const live = bill.status === "OPEN" || issued;
  const balance = balanceOf(bill);
  const canCharge = !stay || stay.booking_status === "CHECKED_IN";

  return (
    <div className={loading && !desk.busy ? "is-busy" : undefined}>
      <GuestStrip id={id} bill={bill} stay={stay} today={today} onLeave={onLeave} />
      {error && <Problem onRetry={reload}>These figures may be out of date. {error}</Problem>}
      {!live && <StartBill id={id} bill={bill} stay={stay} desk={desk} />}
      {live && (
        <div className="bl-settle">
          <article className="bl-paper">
            <header>
              <ArchEmblem />
              <div>
                <h2>Guest folio</h2>
                <p>{issued ? `Invoice ${invoiceNumber(bill)}` : `Booking #${id}`}</p>
              </div>
              {!issued && onDiscount && (
                <button type="button" className="gx-link" disabled={desk.busy} onClick={() => onDiscount(bill)}>
                  {Number(bill.discount) > 0 ? "Change discount" : "Give a discount"}
                </button>
              )}
              {!issued && (
                <button type="button" className="gx-btn gx-outline is-small" disabled={desk.busy || !canCharge} aria-describedby={canCharge ? undefined : "bl-nocharge"} onClick={onAddCharge}>
                  <Plus size={16} aria-hidden="true" /> Add a charge
                </button>
              )}
            </header>
            {!issued && !canCharge && (
              <p className="bl-quiet" id="bl-nocharge">
                Services can be added after the guest checks in.
              </p>
            )}
            {issued && bill.structured_available === false ? (
              <p className="rm-note">{bill.structured_note}</p>
            ) : (
              <ul className="bl-lines" aria-label="Charges">
                {lines.map((line, i) => (
                  <FolioLine key={i} line={line} />
                ))}
              </ul>
            )}
            <Figures rows={billFigures(bill)} />
            {balance && <Figures rows={[[balance.title, balance.amount, balance.clear ? "clear" : "balance"]]} />}
            <Journey payments={payments} bill={bill} onRefund={issued ? undefined : onRefund} />
            {bill.snapshot && (
              <details className="bl-copy">
                <summary>Text copy of the invoice</summary>
                <pre>{bill.snapshot}</pre>
              </details>
            )}
          </article>
          {known(bill.due) && <SettlementTerminal id={id} folio={data} today={today} desk={desk} onInvoice={onInvoice} onDownload={onDownload} />}
        </div>
      )}
    </div>
  );
}
