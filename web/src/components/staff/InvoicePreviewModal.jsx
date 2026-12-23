import { useEffect, useState } from "react";
import { AlertTriangle, AlertCircle } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { label, money } from "../../services/apiClient.js";
import { Dialog } from "../ui/Dialog.jsx";
import { formatStay, readableLine } from "../../utils/displayDate.js";
import { saveBlob } from "../../utils/reportExport.js";
import { Status, Table, SampleBadge } from "./WorkspaceUI.jsx";
import { formatTime } from "../../utils/auditTime.js";
import { methodName } from "../billing/parts.jsx";

export function InvoicePreviewModal({ bookingId, initialFolio = null, onClose }) {
  const { call } = useSession();
  const [summary, setSummary] = useState(null);
  const [charges, setCharges] = useState([]);
  const [payments, setPayments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [downloading, setDownloading] = useState(false);

  useEffect(() => {
    let active = true;
    async function load() {
      if (!bookingId) return;
      setLoading(true);
      setError("");
      try {
        const [billData, payData] = await Promise.all([
          call(`/operations/bill?bookingId=${encodeURIComponent(bookingId)}`),
          call(`/operations/payments?bookingId=${encodeURIComponent(bookingId)}`),
        ]);
        if (!active) return;
        setSummary(billData?.[0] || null);
        setCharges(Array.isArray(billData) ? billData.slice(1) : []);
        setPayments(Array.isArray(payData) ? payData : []);
      } catch (e) {
        if (active) setError(e.message || "Could not load the invoice details.");
      } finally {
        if (active) setLoading(false);
      }
    }
    load();
    return () => {
      active = false;
    };
  }, [bookingId, call]);

  async function handleDownloadPdf() {
    if (downloading || !bookingId) return;
    try {
      setDownloading(true);
      setError("");
      const res = await call(`/operations/invoice/${encodeURIComponent(bookingId)}`);
      const bytes = Uint8Array.from(atob(res.pdf), (c) => c.charCodeAt(0));
      saveBlob(new Blob([bytes], { type: "application/pdf" }), res.filename);
    } catch (e) {
      setError(e.message || "Unable to download the invoice PDF.");
    } finally {
      setDownloading(false);
    }
  }

  function handlePrint() {
    document.body.classList.add("ga-printing-invoice");
    const cleanup = () => document.body.classList.remove("ga-printing-invoice");
    window.addEventListener("afterprint", cleanup, { once: true });
    window.print();
    setTimeout(cleanup, 60000);
  }

  const invoiceNumber =
    summary?.invoice_number ||
    initialFolio?.invoice_number ||
    (initialFolio?.invoice_id ? `GA-${String(initialFolio.invoice_id).padStart(8, "0")}` : `Reservation #${bookingId}`);

  const issued = summary?.issued_at || initialFolio?.issued_at;
  const issuedAt = issued ? formatTime(issued) : "date on original";
  const useSummary = Boolean(summary);
  const guestName = useSummary ? summary.guest || "Guest" : initialFolio?.guest || "Guest";
  const guestPhone = useSummary ? summary.guest_phone || "" : initialFolio?.guest_phone || "";
  const guestEmail = useSummary ? summary.guest_email || "" : initialFolio?.guest_email || "";
  const roomNumber = useSummary ? summary.room || "—" : initialFolio?.room_number || "—";
  const roomType = useSummary ? summary.room_type || "" : initialFolio?.room_type || "";
  const checkIn = summary?.check_in || initialFolio?.check_in || "";
  const checkOut = summary?.check_out || initialFolio?.check_out || "";
  const structuredAvailable = summary?.structured_available === true;
  const dueValue = summary?.due != null ? Number(summary.due) : null;

  return (
    <Dialog wide className="ga-invoice-modal-wrap" title={`Invoice ${invoiceNumber}`} onClose={onClose}>
        {error && (
          <div className="pms-banner error ga-no-print" role="alert">
            <AlertCircle size={16} aria-hidden="true" />
            <span>{error}</span>
          </div>
        )}

        {loading ? (
          <p className="pms-loading" role="status">
            Loading the invoice…
          </p>
        ) : summary ? (
          <div className="ga-invoice-doc" id="ga-printable-invoice">
            <div className="ga-invoice-doc-head">
              <div>
                <h3>Grand Azure</h3>
                <p>Tax invoice {invoiceNumber}</p>
                <p>Issued {issuedAt}</p>
              </div>
              <div className="ga-invoice-doc-badge">
                <Status value={summary.status || "ISSUED"} />
                <span className="ga-invoice-ref">Booking #{bookingId}</span>
                <SampleBadge kind="invoices" id={summary?.invoice_id || initialFolio?.invoice_id} />
              </div>
            </div>

            <div className="ga-invoice-meta-grid">
              <div className="ga-invoice-meta-card">
                <span>Guest</span>
                <strong>{guestName}</strong>
                {guestPhone && <small>{guestPhone}</small>}
                {guestEmail && <small>{guestEmail}</small>}
              </div>
              <div className="ga-invoice-meta-card">
                <span>Stay</span>
                <strong>
                  Room {roomNumber}
                  {roomType ? `, ${label(roomType).toLowerCase()}` : ""}
                </strong>
                <small>
                  {checkIn && checkOut ? formatStay(checkIn, checkOut) : "Dates not recorded"}
                </small>
                {summary.nightly_rate != null && (
                  <small>{money(Number(summary.nightly_rate))} a night</small>
                )}
              </div>
              <div className="ga-invoice-meta-card">
                <span>Total</span>
                <strong>{money(Number(summary.total ?? initialFolio?.invoice_total ?? 0))}</strong>
                <small>Received: {money(Number(summary.received ?? 0))}</small>
                <small>
                  Left to pay:{" "}
                  <strong style={{ color: dueValue > 0 ? "var(--danger-text)" : "inherit" }}>
                    {dueValue != null ? money(dueValue) : "—"}
                  </strong>
                </small>
              </div>
            </div>

            {structuredAvailable ? (
              <div style={{ display: "grid", gap: "8px" }}>
                <h4>Charges</h4>
                <Table
                  headers={["Item", "Price", "Discount", "Tax rate", "Tax", "Total"]}
                  rows={charges}
                  emptyText="No itemized charges were stored."
                  render={(line, i) => (
                    <tr key={i}>
                      <td>{readableLine(line.description)}</td>
                      <td>{money(Number(line.gross))}</td>
                      <td>{money(Number(line.discount))}</td>
                      <td>{line.tax_pct}%</td>
                      <td>{money(Number(line.tax))}</td>
                      <td>
                        <strong>{money(Number(line.total))}</strong>
                      </td>
                    </tr>
                  )}
                />
                <div className="ga-invoice-totals-bar">
                  <span>
                    Subtotal: <strong>{money(Number(summary.subtotal))}</strong>
                  </span>
                  <span>
                    Discount: <strong>{money(Number(summary.discount))}</strong>
                  </span>
                  <span>
                    Tax: <strong>{money(Number(summary.tax))}</strong>
                  </span>
                  <span>
                    Total: <strong>{money(Number(summary.total))}</strong>
                  </span>
                </div>
              </div>
            ) : (
              <div style={{ display: "grid", gap: "10px" }}>
                <div className="pms-banner warn" role="status">
                  <AlertTriangle size={16} aria-hidden="true" />
                  <span>
                    {summary.structured_note ||
                      "Detailed line-item records are unavailable for this archived invoice. Showing the original preserved statement without recalculation."}
                  </span>
                </div>
                {summary.snapshot && <pre className="ga-invoice">{summary.snapshot}</pre>}
              </div>
            )}

            <div style={{ display: "grid", gap: "8px" }}>
              <h4>Payments</h4>
              <Table
                headers={["Paid by", "Amount", "Reference", "Date", "Refunded"]}
                rows={payments}
                emptyText="No individual payment records are attached to this booking."
                render={(p) => (
                  <tr key={p.payment_id}>
                    <td>
                      {methodName(p.payment_method)}
                      <div><SampleBadge kind="payments" id={p.payment_id} /></div>
                    </td>
                    <td>
                      <strong>{money(Number(p.amount))}</strong>
                    </td>
                    <td className="is-ref">{p.transaction_id || "—"}</td>
                    <td>{formatTime(p.payment_date)}</td>
                    <td>{money(Number(p.refunded || 0))}</td>
                  </tr>
                )}
              />
            </div>

            {structuredAvailable && summary.snapshot && (
              <details className="ga-no-print">
                <summary className="gx-link">
                  Text copy of the invoice
                </summary>
                <pre className="ga-invoice" style={{ marginTop: "8px" }}>
                  {summary.snapshot}
                </pre>
              </details>
            )}
          </div>
        ) : null}

        <div className="ga-actions ga-no-print">
          <button type="button" className="gx-btn gx-gold" disabled={loading || !summary} onClick={handlePrint}>
            Print
          </button>
          <button
            type="button"
            className="gx-btn gx-outline"
            disabled={loading || downloading || !summary}
            onClick={handleDownloadPdf}
          >
            {downloading ? "Preparing PDF…" : "Download PDF"}
          </button>
        </div>
    </Dialog>
  );
}
