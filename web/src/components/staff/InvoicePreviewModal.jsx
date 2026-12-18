import { useEffect, useState } from "react";
import { Download, Printer, X, AlertTriangle, AlertCircle, FileText } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { money } from "../../services/apiClient.js";
import { formatDate } from "../../utils/displayDate.js";
import { saveBlob } from "../../utils/reportExport.js";
import { Status, Table, SampleBadge } from "./WorkspaceUI.jsx";
import { labels, format } from "../../pages/staff/advanced/advancedFormat.js";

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

  const issuedAt = summary?.issued_at || initialFolio?.issued_at || "Recorded on original statement";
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
    <div
      className="pms-modal-backdrop ga-invoice-modal-wrap"
      role="dialog"
      aria-modal="true"
      aria-label={`Invoice ${invoiceNumber}`}
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className="pms-modal pms-modal-wide ga-invoice-modal">
        <div className="pms-section-head ga-no-print" style={{ marginBottom: 0 }}>
          <div>
            <h2>Invoice {invoiceNumber}</h2>
            <p className="pms-note" style={{ margin: "2px 0 0" }}>
              Archived original invoice · Issued {issuedAt}
            </p>
          </div>
          <button type="button" className="icon-button" aria-label="Close invoice preview" onClick={onClose}>
            <X size={16} />
          </button>
        </div>

        {error && (
          <div className="pms-banner error ga-no-print" role="alert">
            <AlertCircle size={16} aria-hidden="true" />
            <span>{error}</span>
          </div>
        )}

        {loading ? (
          <p className="pms-loading" role="status">
            Loading original invoice record…
          </p>
        ) : summary ? (
          <div className="ga-invoice-doc" id="ga-printable-invoice">
            <div className="ga-invoice-doc-head">
              <div>
                <span className="ga-invoice-kicker">Grand Azure Hotel Management</span>
                <h3>Tax Invoice / Folio Statement</h3>
                <p>
                  Invoice <strong>{invoiceNumber}</strong> · Issued {issuedAt}
                </p>
              </div>
              <div className="ga-invoice-doc-badge">
                <Status value={summary.status || "ISSUED"} />
                <span className="ga-invoice-ref">Reservation #{bookingId}</span>
                <SampleBadge kind="invoices" id={summary?.invoice_id || initialFolio?.invoice_id} />
              </div>
            </div>

            <div className="ga-invoice-meta-grid">
              <div className="ga-invoice-meta-card">
                <span>Guest details</span>
                <strong>{guestName}</strong>
                {guestPhone && <small>{guestPhone}</small>}
                {guestEmail && <small>{guestEmail}</small>}
              </div>
              <div className="ga-invoice-meta-card">
                <span>Room &amp; stay dates</span>
                <strong>
                  Room {roomNumber}
                  {roomType ? ` · ${labels(roomType)}` : ""}
                </strong>
                <small>
                  {checkIn && checkOut ? `${formatDate(checkIn)} – ${formatDate(checkOut)}` : "Stay dates unavailable"}
                </small>
                {summary.nightly_rate != null && (
                  <small>Locked nightly rate: {money(Number(summary.nightly_rate))}</small>
                )}
              </div>
              <div className="ga-invoice-meta-card">
                <span>Archived balance</span>
                <strong>{money(Number(summary.total ?? initialFolio?.invoice_total ?? 0))}</strong>
                <small>Payments received: {money(Number(summary.received ?? 0))}</small>
                <small>
                  Outstanding balance:{" "}
                  <strong style={{ color: dueValue > 0 ? "var(--alert)" : "inherit" }}>
                    {dueValue != null ? money(dueValue) : "—"}
                  </strong>
                </small>
              </div>
            </div>

            {structuredAvailable ? (
              <div style={{ display: "grid", gap: "8px" }}>
                <h4>Original Room &amp; Service Charges</h4>
                <Table
                  headers={["Description", "Gross", "Discount", "Tax %", "Tax", "Total"]}
                  rows={charges}
                  emptyText="No itemized charges were stored."
                  render={(line, i) => (
                    <tr key={i}>
                      <td>{line.description}</td>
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
                    Invoice Total: <strong>{money(Number(summary.total))}</strong>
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
              <h4>Original Payment History</h4>
              <Table
                headers={["Method", "Amount", "Reference", "Payment Date", "Refunded"]}
                rows={payments}
                emptyText="No individual payment records are attached to this booking."
                render={(p) => (
                  <tr key={p.payment_id}>
                    <td>
                      {labels(p.payment_method)}
                      <div><SampleBadge kind="payments" id={p.payment_id} /></div>
                    </td>
                    <td>
                      <strong>{money(Number(p.amount))}</strong>
                    </td>
                    <td>{p.transaction_id || "—"}</td>
                    <td>{format("payment_date", p.payment_date)}</td>
                    <td>{money(Number(p.refunded || 0))}</td>
                  </tr>
                )}
              />
            </div>

            {structuredAvailable && summary.snapshot && (
              <details className="ga-no-print">
                <summary className="gx-link" style={{ display: "inline-flex", alignItems: "center", gap: "6px" }}>
                  <FileText size={14} aria-hidden="true" /> View original archived text receipt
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
            <Printer size={14} aria-hidden="true" /> Print invoice
          </button>
          <button
            type="button"
            className="gx-btn gx-outline"
            disabled={loading || downloading || !summary}
            onClick={handleDownloadPdf}
          >
            <Download size={14} aria-hidden="true" /> {downloading ? "Preparing PDF…" : "Download PDF"}
          </button>
          <button type="button" className="gx-btn gx-outline" onClick={onClose}>
            Close
          </button>
        </div>
      </div>
    </div>
  );
}
