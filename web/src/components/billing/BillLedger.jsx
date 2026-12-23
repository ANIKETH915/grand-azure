import { FileText, ReceiptText, SearchX } from "lucide-react";
import { formatStay } from "../../utils/displayDate.js";
import { useBillCounts, useStatement } from "../../hooks/useBilling.js";
import { ArchEmblem } from "../workspace/WorkspaceSidebar.jsx";
import { SampleBadge } from "../staff/WorkspaceUI.jsx";
import { DetailPane, Empty, pickWithArrows } from "../frontdesk/parts.jsx";
import { StatusSummary, useDrawer } from "../rooms/parts.jsx";
import { SearchBox } from "./SearchBox.jsx";
import { BillChips, Figures, PageTurner, Problem, Skeleton, balanceOf, billFigures, invoiceNumber, rupees } from "./parts.jsx";

function BillEntry({ folio, on, today, onPick }) {
  return (
    <li>
      <button type="button" data-pick={folio.booking_id} className={"bl-bill" + (on ? " is-on" : "")} aria-pressed={on} onClick={onPick}>
        <span className="bl-stub">
          <b>#{folio.booking_id}</b>
          <span>Room {folio.room_number}</span>
        </span>
        <span className="bl-bill-guest">
          <strong>
            {folio.guest} <SampleBadge kind="bookings" id={folio.booking_id} />
          </strong>
          <span>{formatStay(folio.check_in, folio.check_out)}</span>
        </span>
        <BillChips folio={folio} today={today} />
        <span className="bl-bill-sum">
          <b>{rupees(folio.invoice_total ?? folio.total_amount)}</b>
          <small>{folio.invoice_id ? "Invoice total" : "Room, before tax"}</small>
        </span>
      </button>
    </li>
  );
}

/** What this guest owes, in the server's figures. */
function SettlementStatement({ folio, today, stamp, onOpen, onInvoice }) {
  const { data: bill, error, reload } = useStatement(folio.booking_id, stamp);
  const balance = balanceOf(bill);
  const started = bill && bill.status !== "NOT_OPEN" && bill.status !== "CANCELLED";
  return (
    <article className="bl-statement">
      <span className="fd-paper-line" aria-hidden="true" />
      <header>
        <ArchEmblem />
        <h2>Settlement statement</h2>
        <p>
          {folio.guest}
          <small>
            Booking #{folio.booking_id}, room {folio.room_number}
          </small>
        </p>
      </header>
      {error && <Problem onRetry={reload}>{error}</Problem>}
      {bill === undefined && !error && <Skeleton what="the statement" lines={4} />}
      {bill?.status === "NOT_OPEN" && (
        <>
          <Figures rows={[["Room, before tax", rupees(bill.room_amount), "balance"]]} />
          <p className="bl-quiet">No bill has been started for this booking yet.</p>
        </>
      )}
      {bill?.status === "CANCELLED" && <p className="bl-quiet">This booking was cancelled, so there is nothing to bill.</p>}
      {started && (
        <>
          {balance && <Figures rows={[[balance.title, balance.amount, balance.clear ? "clear" : "balance"]]} />}
          <Figures rows={billFigures(bill)} />
        </>
      )}
      <BillChips folio={folio} today={today} />
      <div className="rm-actions">
        <button type="button" className="gx-btn gx-gold" onClick={() => onOpen(folio.booking_id)}>
          <ReceiptText size={17} aria-hidden="true" /> Open bill
        </button>
        {folio.invoice_id && (
          <button type="button" className="gx-btn gx-outline" onClick={() => onInvoice(folio)}>
            <FileText size={17} aria-hidden="true" /> View invoice
            <span className="sr-only"> {invoiceNumber(folio)}</span>
          </button>
        )}
      </div>
    </article>
  );
}

const STATES = [
  { key: "", from: "all", title: "All bills" },
  { key: "PENDING", title: "Not paid", tone: "warn" },
  { key: "PARTIAL", title: "Part paid", tone: "info" },
  { key: "PAID", title: "Paid", tone: "good" },
  { key: "REFUNDED", title: "Refunded", tone: "plain" },
];

export function BillLedger({ history, today, stamp, picked, setPicked, onOpen, onInvoice }) {
  const drawer = useDrawer();
  const { filters, updateFilter, rows, error, loading } = history;
  const counts = useBillCounts(filters.q, stamp, true);
  const shown = rows?.find((f) => f.booking_id === picked) || rows?.[0];

  return (
    <>
      <StatusSummary
        name="Filter bills by payment"
        value={filters.paymentStatus}
        onChange={(paymentStatus) => updateFilter({ paymentStatus })}
        items={STATES.map(({ key, from = key, ...rest }) => ({ key, ...rest, count: counts.error ? undefined : counts.data?.[from]?.toLocaleString("en-IN") }))}
      />
      <div className="fd-tools">
        <div className="fd-filters">
          <SearchBox value={filters.q} onChange={(q) => updateFilter({ q })} name="Find a bill" hint="Guest, phone, room or booking number" />
          <label className="fd-filter rm-by-status">
            <span>Payment</span>
            <select value={filters.paymentStatus} onChange={(e) => updateFilter({ paymentStatus: e.target.value })}>
              {STATES.map((s) => (
                <option key={s.key} value={s.key}>
                  {s.key ? s.title : "Any"}
                </option>
              ))}
            </select>
          </label>
        </div>
      </div>
      {error && <Problem onRetry={history.reload}>{error}</Problem>}
      {!rows && !error && <Skeleton what="bills" lines={7} />}
      {rows && !shown && !error && (
        <Empty icon={SearchX} title={filters.q || filters.paymentStatus ? "No bills match." : "No bookings to bill yet."}>
          {(filters.q || filters.paymentStatus) && (
            <button
              type="button"
              className="gx-btn gx-outline"
              onClick={() => updateFilter({ q: "", paymentStatus: "" })}
            >
              Clear filters
            </button>
          )}
        </Empty>
      )}
      {shown && (
        <div className={"fd-split rm-split" + (loading ? " is-busy" : "")}>
          <div className="bl-register">
            <ul onKeyDown={pickWithArrows}>
              {rows.map((folio) => (
                <BillEntry
                  key={folio.booking_id}
                  folio={folio}
                  today={today}
                  on={folio.booking_id === shown.booking_id}
                  onPick={() => {
                    setPicked(folio.booking_id);
                    drawer.show();
                  }}
                />
              ))}
            </ul>
            <PageTurner history={history} noun="bills" />
          </div>
          <DetailPane open={drawer.open} name={"Bill for booking " + shown.booking_id} stamp={shown.booking_id} onClose={drawer.close}>
            <SettlementStatement folio={shown} today={today} stamp={stamp} onOpen={onOpen} onInvoice={onInvoice} />
          </DetailPane>
        </div>
      )}
    </>
  );
}
