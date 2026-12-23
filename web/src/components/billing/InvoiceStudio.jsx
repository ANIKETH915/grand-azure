import { useEffect, useRef, useState } from "react";
import { AlignLeft, Download, FileText, FileX2, Printer, ReceiptText, X, ZoomIn, ZoomOut } from "lucide-react";
import { buildYearOptions } from "../../hooks/useFolioHistory.js";
import { useInvoicePdf, useStatement } from "../../hooks/useBilling.js";
import { formatStay } from "../../utils/displayDate.js";
import { formatTime } from "../../utils/auditTime.js";
import { saveBlob } from "../../utils/reportExport.js";
import { SampleBadge } from "../staff/WorkspaceUI.jsx";
import { DetailPane, Empty, PaymentChip, pickWithArrows } from "../frontdesk/parts.jsx";
import { useDrawer } from "../rooms/parts.jsx";
import { SearchBox } from "./SearchBox.jsx";
import { PageTurner, Problem, Skeleton, invoiceNumber, rupees } from "./parts.jsx";

const ZOOMS = [1, 1.35, 1.75, 2.4];

export const savePdf = ({ bytes, filename }) => saveBlob(new Blob([bytes], { type: "application/pdf" }), filename);

function printPages() {
  document.body.classList.add("bl-printing");
  const done = () => document.body.classList.remove("bl-printing");
  window.addEventListener("afterprint", done, { once: true });
  window.print();
}

function TextCopy({ id }) {
  const { data, error, reload } = useStatement(id, 0);
  if (error) return <Problem onRetry={reload}>{error}</Problem>;
  if (data === undefined) return <Skeleton what="the text" lines={6} />;
  return data?.snapshot ? <pre className="bl-text">{data.snapshot}</pre> : <p className="bl-quiet">There is no text copy of this invoice.</p>;
}

/** The desk the invoice lies on. The pages are the ones in the PDF, not a redrawing of them. */
function InvoiceDesk({ folio, active, onOpen }) {
  const number = invoiceNumber(folio);
  const pdf = useInvoicePdf(active ? folio.booking_id : null);
  const [zoom, setZoom] = useState(0);
  const [asText, setAsText] = useState(false);
  const [ready, setReady] = useState(0);
  const canvas = useRef(null);
  useEffect(() => {
    setReady(0);
    canvas.current.scrollTo(0, 0);
  }, [folio.booking_id]);
  const { pages, data } = pdf;
  const unreadable = data && !data.images.length;

  return (
    <article className="bl-viewer" aria-label={"Invoice " + number}>
      <header>
        <div>
          <h2>{number}</h2>
          <p>{folio.issued_at ? "Issued " + formatTime(folio.issued_at) : folio.guest}</p>
        </div>
        <div className="bl-tools" role="toolbar" aria-label="Invoice tools">
          <button type="button" className="icon-button" aria-label="Zoom out" title="Zoom out" disabled={asText || !zoom} onClick={() => setZoom((z) => z - 1)}>
            <ZoomOut size={19} aria-hidden="true" />
          </button>
          <button type="button" className="icon-button" aria-label="Zoom in" title="Zoom in" disabled={asText || zoom === ZOOMS.length - 1} onClick={() => setZoom((z) => z + 1)}>
            <ZoomIn size={19} aria-hidden="true" />
          </button>
          <button type="button" className="icon-button" aria-label="Read as text" title="Read as text" aria-pressed={asText} onClick={() => setAsText((v) => !v)}>
            <AlignLeft size={19} aria-hidden="true" />
          </button>
          <button type="button" className="gx-btn gx-outline is-small" onClick={() => onOpen(folio.booking_id)}>
            <ReceiptText size={16} aria-hidden="true" /> Open bill
          </button>
          <button type="button" className="gx-btn gx-outline is-small" disabled={asText || !pages.length || ready < pages.length} onClick={printPages}>
            <Printer size={16} aria-hidden="true" /> Print
          </button>
          <button type="button" className="gx-btn gx-gold is-small" disabled={!data} onClick={() => savePdf(data)}>
            <Download size={16} aria-hidden="true" /> Download PDF
          </button>
        </div>
      </header>
      <div className="bl-canvas" ref={canvas} tabIndex={0} role="region" aria-label="Invoice pages" style={{ "--zoom": ZOOMS[zoom] }}>
        {asText ? (
          <TextCopy id={folio.booking_id} />
        ) : pdf.error ? (
          <Problem onRetry={pdf.reload}>The invoice could not be opened. {pdf.error}</Problem>
        ) : unreadable ? (
          <Empty icon={FileX2} title="This invoice can’t be shown here. Download the PDF to read it." />
        ) : pages.length ? (
          <div className="bl-pages">
            {pages.map((url, i) => (
              <img
                key={url}
                src={url}
                width="1240"
                height="1754"
                alt={`Invoice ${number}, page ${i + 1} of ${pages.length}. Use “Read as text” to hear it.`}
                onLoad={() => setReady((n) => n + 1)}
              />
            ))}
          </div>
        ) : (
          <div className="bl-pages" role="status">
            <span className="sr-only">Loading the invoice</span>
            <span className="bl-page-wait ws-shimmer" />
          </div>
        )}
      </div>
    </article>
  );
}

const EVERY = { q: "", year: "", from: "", to: "" };

export function InvoiceStudio({ history, scope, setScope, picked, setPicked, onOpen, openNow }) {
  const drawer = useDrawer();
  const { filters, updateFilter, rows, error, loading } = history;
  const years = buildYearOptions(12);
  const shown = rows?.find((f) => f.booking_id === picked) || rows?.[0];
  const filtered = Object.keys(EVERY).some((k) => filters[k]);
  // On a narrow screen an invoice is only fetched once it is opened.
  const active = drawer.open || !drawer.narrow;

  // Coming from a bill, the invoice asked for opens straight away on a narrow screen too.
  useEffect(() => {
    if (openNow && rows?.some((f) => f.booking_id === picked)) drawer.show();
  }, [openNow, rows]);

  function clear() {
    setScope("all");
    updateFilter(EVERY);
  }

  return (
    <>
      <div className="fd-tools">
        <div className="fd-filters">
          <SearchBox value={filters.q} onChange={(q) => updateFilter({ q })} name="Find an invoice" hint="Guest, phone, room or invoice number" />
          <label className="fd-filter">
            <span>Stay was</span>
            <select
              value={scope}
              onChange={(e) => {
                setScope(e.target.value);
                updateFilter({ from: "", to: "", year: e.target.value === "year" ? String(years[1]) : "" });
              }}
            >
              <option value="all">Any time</option>
              <option value="year">In a year</option>
              <option value="range">Between two dates</option>
            </select>
          </label>
          {scope === "year" && (
            <label className="fd-filter">
              <span>Year</span>
              <select value={filters.year} onChange={(e) => updateFilter({ year: e.target.value })}>
                {years.map((y) => (
                  <option key={y} value={String(y)}>
                    {y}
                  </option>
                ))}
              </select>
            </label>
          )}
          {scope === "range" &&
            [["from", "From"], ["to", "To"]].map(([key, name]) => (
              <label className="fd-filter" key={key}>
                <span>{name}</span>
                <input type="date" value={filters[key]} onChange={(e) => updateFilter({ [key]: e.target.value })} />
              </label>
            ))}
          {(filtered || scope !== "all") && (
            <button type="button" className="gx-link" onClick={clear}>
              <X size={16} aria-hidden="true" /> Clear
            </button>
          )}
        </div>
      </div>
      {error && <Problem onRetry={history.reload}>{error}</Problem>}
      {!rows && !error && <Skeleton what="invoices" lines={6} />}
      {rows && !shown && !error && (
        <Empty icon={FileText} title={filtered ? "No invoices match." : "No invoices have been issued yet."}>
          {filtered ? (
            <button type="button" className="gx-btn gx-outline" onClick={clear}>
              Clear filters
            </button>
          ) : (
            <p>An invoice appears here once a bill is fully paid and issued.</p>
          )}
        </Empty>
      )}
      {shown && (
        <div className={"bl-studio" + (loading ? " is-busy" : "")}>
          <section className="bl-archive" aria-label="Invoices">
            <ul onKeyDown={pickWithArrows}>
              {rows.map((f) => (
                <li key={f.booking_id}>
                  <button
                    type="button"
                    data-pick={f.booking_id}
                    className={"bl-invoice" + (f.booking_id === shown.booking_id ? " is-on" : "")}
                    aria-pressed={f.booking_id === shown.booking_id}
                    onClick={() => {
                      setPicked(f.booking_id);
                      drawer.show();
                    }}
                  >
                    <FileText size={20} strokeWidth={1.5} aria-hidden="true" />
                    <span>
                      <strong>
                        {invoiceNumber(f)} <SampleBadge kind="invoices" id={f.invoice_id} />
                      </strong>
                      <b>{rupees(f.invoice_total ?? f.total_amount)}</b>
                      <span>{f.guest}</span>
                      <PaymentChip status={f.payment_status} />
                      <small>
                        Room {f.room_number}, {formatStay(f.check_in, f.check_out)}
                      </small>
                    </span>
                  </button>
                </li>
              ))}
            </ul>
            <PageTurner history={history} noun="invoices" />
          </section>
          <DetailPane open={drawer.open} name={"Invoice " + invoiceNumber(shown)} stamp="viewer" onClose={drawer.close}>
            <InvoiceDesk folio={shown} active={active} onOpen={onOpen} />
          </DetailPane>
        </div>
      )}
    </>
  );
}
