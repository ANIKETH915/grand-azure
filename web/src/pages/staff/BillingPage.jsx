import { useEffect, useRef, useState } from "react";
import { useLocation } from "react-router-dom";
import {
  Receipt,
  CreditCard,
  FileText,
  Plus,
  Download,
  RefreshCw,
  CheckCircle2,
  AlertCircle,
  X,
  Percent,
  Settings2,
  Eye,
  Inbox,
  Printer,
  Search,
} from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { money, newUuid } from "../../services/apiClient.js";
import { hotelToday } from "../../utils/stay.js";
import { formatDate } from "../../utils/displayDate.js";
import { Head, Field, Status, Table, Metric, HistoryPager, ConfirmDialog, SampleBadge } from "../../components/staff/WorkspaceUI.jsx";
import { InvoicePreviewModal } from "../../components/staff/InvoicePreviewModal.jsx";
import { useFolioHistory, buildYearOptions } from "../../hooks/useFolioHistory.js";
import { labels, format, defaults } from "./advanced/advancedFormat.js";
import { saveBlob } from "../../utils/reportExport.js";

const PAYMENT_METHODS = ["CASH", "UPI", "CREDIT_CARD", "DEBIT_CARD", "NET_BANKING"];
const HIDDEN_FOLIO_KEYS = new Set(["snapshot", "structured_available", "structured_note", "invoice_id", "guest_email"]);

function Modal({ title, wide = false, onClose, children }) {
  return (
    <div
      className="pms-modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label={title}
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className={"pms-modal" + (wide ? " pms-modal-wide" : "")}>
        <div className="pms-section-head" style={{ marginBottom: 0 }}>
          <h2>{title}</h2>
          <button type="button" className="icon-button" aria-label="Close dialog" onClick={onClose}>
            <X size={16} />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}

export function BillingWorkspace() {
  const { call, account, isDemo, isSample } = useSession();
  const location = useLocation();
  const isAdmin = account.role === "ADMIN";
  const initialBooking = new URLSearchParams(location.search).get("booking") || "";

  const [tab, setTab] = useState(initialBooking ? "folio" : "overview");
  const [bookingId, setBookingId] = useState(initialBooking);
  const [pickerQuery, setPickerQuery] = useState("");
  const [pickerOptions, setPickerOptions] = useState([]);
  const [pickerLoading, setPickerLoading] = useState(false);

  const overviewHistory = useFolioHistory({ enabled: tab === "overview", pageSize: 20 });
  const invoiceHistory = useFolioHistory({
    enabled: tab === "invoices",
    pageSize: 20,
    fixed: { invoicedOnly: "true" },
  });
  const [invScope, setInvScope] = useState("all"); // 'all' | 'year' | 'range'
  const years = buildYearOptions(12);

  const [billRows, setBillRows] = useState([]);
  const [payments, setPayments] = useState([]);
  const [catalog, setCatalog] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [modal, setModal] = useState(null); // 'charge' | 'payment' | 'discount' | 'refund' | 'catalog'
  const [refundTarget, setRefundTarget] = useState(null);
  const [previewTarget, setPreviewTarget] = useState(null);
  const [confirmState, setConfirmState] = useState(null);
  const [editService, setEditService] = useState(null);
  const lock = useRef(false);
  const intentRequestId = useRef("");

  function openActionModal(nextModal) {
    intentRequestId.current = newUuid();
    setModal(nextModal);
  }

  useEffect(() => {
    const qBooking = new URLSearchParams(location.search).get("booking") || "";
    if (qBooking) {
      setBookingId(qBooking);
      setTab("folio");
    }
  }, [location.search]);

  useEffect(() => {
    if (tab !== "folio") return;
    const ac = new AbortController();
    const timer = setTimeout(async () => {
      try {
        setPickerLoading(true);
        const q = pickerQuery.trim();
        const url = `/operations/folios?limit=25&offset=0${q ? `&q=${encodeURIComponent(q)}` : ""}`;
        const list = await call(url, { signal: ac.signal });
        if (!ac.signal.aborted) setPickerOptions(Array.isArray(list) ? list : []);
      } catch {
        if (!ac.signal.aborted) setPickerOptions([]);
      } finally {
        if (!ac.signal.aborted) setPickerLoading(false);
      }
    }, 180);
    return () => {
      clearTimeout(timer);
      ac.abort();
    };
  }, [tab, pickerQuery, call]);

  async function loadFolioDetails(id = bookingId) {
    if (!id || !/^\d+$/.test(String(id))) {
      setBillRows([]);
      setPayments([]);
      return;
    }
    try {
      setLoading(true);
      const [bData, pData, cData] = await Promise.all([
        call(`/operations/bill?bookingId=${encodeURIComponent(id)}`),
        call(`/operations/payments?bookingId=${encodeURIComponent(id)}`),
        call(`/operations/catalog?limit=100`),
      ]);
      setBillRows(bData);
      setPayments(pData);
      setCatalog(cData);
      setError("");
    } catch (e) {
      setError(e.message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (tab === "folio" && bookingId) {
      loadFolioDetails(bookingId);
    }
  }, [tab, bookingId]);

  async function executeOp(actionKey, body, successMsg) {
    if (lock.current) return;
    lock.current = true;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const reqId = intentRequestId.current || newUuid();
      intentRequestId.current = reqId;
      await call("/operations/" + actionKey, {
        method: "POST",
        body: { ...body, requestId: reqId },
      });
      intentRequestId.current = "";
      setNotice(successMsg || "Changes saved successfully.");
      setModal(null);
      setRefundTarget(null);
      setConfirmState(null);
      setEditService(null);
      if (tab === "overview") overviewHistory.reload();
      if (tab === "invoices") invoiceHistory.reload();
      if (bookingId) await loadFolioDetails(bookingId);
    } catch (e) {
      setError(e.message);
      setConfirmState(null);
    } finally {
      lock.current = false;
      setBusy(false);
    }
  }

  function postOp(actionKey, body, confirmTitle, confirmMsg, successMsg) {
    if (confirmMsg) {
      if (!intentRequestId.current) intentRequestId.current = newUuid();
      setConfirmState({
        title: confirmTitle || "Confirm action",
        message: confirmMsg,
        confirmLabel: confirmTitle || "Confirm",
        run: () => executeOp(actionKey, body, successMsg),
      });
      return;
    }
    executeOp(actionKey, body, successMsg);
  }

  async function downloadPdf(id) {
    if (lock.current) return;
    lock.current = true;
    setBusy(true);
    setError("");
    try {
      const data = await call("/operations/invoice/" + encodeURIComponent(id));
      const bytes = Uint8Array.from(atob(data.pdf), (c) => c.charCodeAt(0));
      saveBlob(new Blob([bytes], { type: "application/pdf" }), data.filename);
      setNotice(`Invoice ${data.filename} downloaded.`);
    } catch (e) {
      setError(e.message);
    } finally {
      lock.current = false;
      setBusy(false);
    }
  }

  function openFolio(id) {
    setBookingId(String(id));
    setNotice("");
    setError("");
    setTab("folio");
  }

  const folios = overviewHistory.rows || [];
  const invoices = invoiceHistory.rows || [];
  const summary = billRows[0] || null;
  const chargeLines = billRows.slice(1);
  const activeCatalog = catalog.filter((c) => c.active);
  const folioStatus = String(summary?.status || "").toUpperCase();
  const isIssued = folioStatus === "ISSUED";
  const isNotOpen = folioStatus === "NOT_OPEN";
  const isCancelled = folioStatus === "CANCELLED";

  return (
    <>
      <Head
        title="Billing & Payments"
        actions={
          <>
            {isAdmin && (
              <button
                type="button"
                className="gx-btn gx-outline"
                onClick={async () => {
                  try {
                    const c = await call("/operations/catalog?limit=100");
                    setCatalog(c);
                  } catch (e) {
                    setError(e.message);
                  }
                  setEditService(null);
                  setModal("catalog");
                }}
              >
                <Settings2 size={15} aria-hidden="true" /> Service catalog
              </button>
            )}
            <button
              type="button"
              className="gx-btn gx-outline"
              disabled={loading || busy}
              onClick={() => {
                if (tab === "overview") overviewHistory.reload();
                if (tab === "invoices") invoiceHistory.reload();
                if (tab === "folio" && bookingId) loadFolioDetails(bookingId);
              }}
            >
              <RefreshCw size={14} aria-hidden="true" /> Refresh
            </button>
          </>
        }
      >
        Manage active guest folios, service charges, payment receipts, checkout settlement, and archived invoices.
      </Head>

      <div className="pms-toolbar">
        <div className="pms-tabs" role="tablist" aria-label="Billing views">
          <button
            type="button"
            role="tab"
            aria-selected={tab === "overview"}
            className={"pms-tab" + (tab === "overview" ? " active" : "")}
            onClick={() => setTab("overview")}
          >
            <Receipt size={14} aria-hidden="true" />
            <span>Billing Overview</span>
            <span className="pms-tab-count">{overviewHistory.total ?? "—"}</span>
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={tab === "folio"}
            className={"pms-tab" + (tab === "folio" ? " active" : "")}
            onClick={() => setTab("folio")}
          >
            <CreditCard size={14} aria-hidden="true" />
            <span>Guest Folio &amp; Checkout</span>
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={tab === "invoices"}
            className={"pms-tab" + (tab === "invoices" ? " active" : "")}
            onClick={() => setTab("invoices")}
          >
            <FileText size={14} aria-hidden="true" />
            <span>Invoice History</span>
            <span className="pms-tab-count">{invoiceHistory.total ?? "All"}</span>
          </button>
        </div>
      </div>

      {error && (
        <div className="pms-banner error" role="alert">
          <AlertCircle size={16} aria-hidden="true" />
          <span>{error}</span>
        </div>
      )}
      {notice && (
        <div className="pms-banner success" role="status">
          <CheckCircle2 size={16} aria-hidden="true" />
          <span>{notice}</span>
        </div>
      )}

      {/* TAB 1: BILLING OVERVIEW */}
      {tab === "overview" && (
        <>
          <div className="pms-metrics">
            <Metric name="Total matching folios" value={overviewHistory.total ?? folios.length} />
            <Metric
              name="Paid (this page)"
              value={folios.filter((f) => f.payment_status === "PAID").length}
              tone="available"
            />
            <Metric
              name="Pending / Partial (page)"
              value={folios.filter((f) => ["PENDING", "PARTIAL"].includes(f.payment_status)).length}
              tone="cleaning"
            />
            <Metric
              name="Invoiced (this page)"
              value={folios.filter((f) => f.invoice_id).length}
            />
          </div>

          <section className="pms-panel">
            <div className="pms-toolbar">
              <Field title="Search folios">
                <input
                  value={overviewHistory.filters.q}
                  onChange={(e) => overviewHistory.updateFilter({ q: e.target.value })}
                  placeholder="Guest, phone, room, or booking #"
                />
              </Field>
              <Field title="Payment status">
                <select
                  value={overviewHistory.filters.paymentStatus}
                  onChange={(e) => overviewHistory.updateFilter({ paymentStatus: e.target.value })}
                >
                  <option value="">All payment statuses</option>
                  {["PENDING", "PARTIAL", "PAID", "REFUNDED"].map((s) => (
                    <option key={s} value={s}>
                      {labels(s)}
                    </option>
                  ))}
                </select>
              </Field>
            </div>

            {overviewHistory.error && (
              <div className="pms-banner error" role="alert">
                <AlertCircle size={16} aria-hidden="true" />
                <span>{overviewHistory.error}</span>
              </div>
            )}

            {overviewHistory.loading && !overviewHistory.rows ? (
              <p className="pms-loading" role="status">
                Loading guest folios…
              </p>
            ) : (
              <>
                <Table
                  headers={["Reservation", "Guest & Phone", "Room", "Stay Dates", "Amount", "Stay Status", "Payment", "Actions"]}
                  rows={folios}
                  emptyText="No guest folios match your search."
                  render={(f) => (
                    <tr key={f.booking_id}>
                      <td>
                        <strong>#{f.booking_id}</strong>
                        <div><SampleBadge kind="bookings" id={f.booking_id} /></div>
                      </td>
                      <td>
                        <div>{f.guest}</div>
                        {f.guest_phone && (
                          <div style={{ fontSize: "12px", color: "var(--muted)" }}>{f.guest_phone}</div>
                        )}
                      </td>
                      <td>Room {f.room_number}</td>
                      <td>
                        {formatDate(f.check_in)} – {formatDate(f.check_out)}
                      </td>
                      <td>{money(Number(f.invoice_total ?? f.total_amount))}</td>
                      <td>
                        <Status value={f.booking_status} />
                      </td>
                      <td>
                        <Status value={f.payment_status} />
                      </td>
                      <td>
                        <div className="pms-row-actions">
                          <button
                            type="button"
                            className="gx-btn gx-gold"
                            onClick={() => openFolio(f.booking_id)}
                          >
                            Open folio
                          </button>
                          {f.invoice_id && (
                            <button
                              type="button"
                              className="gx-link"
                              disabled={busy}
                              onClick={() => setPreviewTarget(f)}
                            >
                              Preview
                            </button>
                          )}
                          {f.invoice_id && (
                            <button
                              type="button"
                              className="gx-link"
                              disabled={busy}
                              onClick={() => downloadPdf(f.booking_id)}
                            >
                              PDF
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  )}
                />
                <HistoryPager history={overviewHistory} noun="folios" />
              </>
            )}
          </section>
        </>
      )}

      {/* TAB 2: GUEST FOLIO & CHECKOUT */}
      {tab === "folio" && (
        <section className="pms-panel" style={{ display: "grid", gap: "18px" }}>
          <div className="pms-toolbar" style={{ marginBottom: 0 }}>
            <Field title="Find reservation or guest">
              <div style={{ position: "relative", display: "flex", alignItems: "center" }}>
                <Search
                  size={15}
                  aria-hidden="true"
                  style={{ position: "absolute", left: "12px", color: "var(--muted)", pointerEvents: "none" }}
                />
                <input
                  value={pickerQuery}
                  onChange={(e) => setPickerQuery(e.target.value)}
                  placeholder="Type guest name, phone, room, or booking #"
                  style={{ paddingLeft: "34px" }}
                />
              </div>
            </Field>
            <Field title={pickerLoading ? "Searching matching folios…" : "Select reservation folio"}>
              <select value={bookingId} onChange={(e) => setBookingId(e.target.value)}>
                <option value="">Choose a matching reservation…</option>
                {bookingId &&
                  !pickerOptions.some((f) => String(f.booking_id) === String(bookingId)) && (
                    <option value={bookingId}>Reservation #{bookingId} (currently open)</option>
                  )}
                {pickerOptions.map((f) => (
                  <option key={f.booking_id} value={f.booking_id}>
                    {f.guest} · Room {f.room_number} · {formatDate(f.check_in)} (#{f.booking_id} ·{" "}
                    {labels(f.booking_status)})
                  </option>
                ))}
              </select>
            </Field>
            {bookingId && (
              <div className="pms-toolbar-end" style={{ display: "flex", gap: "8px", flexWrap: "wrap" }}>
                {isNotOpen && (
                  <button
                    type="button"
                    className="gx-btn gx-gold"
                    disabled={busy}
                    onClick={() => postOp("open-folio", { bookingId }, null, null, "Billing account opened.")}
                  >
                    Open billing account
                  </button>
                )}
                {!isNotOpen && !isIssued && !isCancelled && (
                  <>
                    <button
                      type="button"
                      className="gx-btn gx-gold"
                      disabled={busy}
                      onClick={() => openActionModal("charge")}
                    >
                      <Plus size={14} aria-hidden="true" /> Add service charge
                    </button>
                    <button
                      type="button"
                      className="gx-btn gx-outline"
                      disabled={busy}
                      onClick={() => openActionModal("payment")}
                    >
                      <CreditCard size={14} aria-hidden="true" /> Record payment
                    </button>
                    {isAdmin && (
                      <button
                        type="button"
                        className="gx-btn gx-outline"
                        disabled={busy}
                        onClick={() => openActionModal("discount")}
                      >
                        <Percent size={14} aria-hidden="true" /> Set discount
                      </button>
                    )}
                    <button
                      type="button"
                      className="gx-btn gx-outline"
                      disabled={busy}
                      onClick={() =>
                        postOp(
                          "finalize",
                          { bookingId },
                          "Issue Final Invoice",
                          "Finalize this invoice? Once issued, the invoice amounts and statement become permanent and cannot be edited.",
                          "Final invoice issued."
                        )
                      }
                    >
                      <FileText size={14} aria-hidden="true" /> Issue final invoice
                    </button>
                  </>
                )}
                {isIssued && (
                  <>
                    <button
                      type="button"
                      className="gx-btn gx-gold"
                      disabled={busy}
                      onClick={() =>
                        setPreviewTarget({
                          booking_id: bookingId,
                          invoice_id: summary?.invoice_id,
                          invoice_number: summary?.invoice_number,
                          issued_at: summary?.issued_at,
                          guest: summary?.guest,
                          room_number: summary?.room,
                          check_in: summary?.check_in,
                          check_out: summary?.check_out,
                          invoice_total: summary?.total,
                        })
                      }
                    >
                      <Printer size={14} aria-hidden="true" /> Preview &amp; Print
                    </button>
                    <button
                      type="button"
                      className="gx-btn gx-outline"
                      disabled={busy}
                      onClick={() => downloadPdf(bookingId)}
                    >
                      <Download size={14} aria-hidden="true" /> Download PDF
                    </button>
                  </>
                )}
              </div>
            )}
          </div>

          {!bookingId ? (
            <div className="pms-empty">
              <Inbox size={20} aria-hidden="true" />
              <span>Search above or open a folio from Billing Overview to manage charges and payments.</span>
            </div>
          ) : loading ? (
            <p className="pms-loading" role="status">
              Loading guest folio…
            </p>
          ) : summary ? (
            <>
              {(isSample("invoices", summary.invoice_id) || isSample("folios", bookingId) || isSample("bookings", bookingId)) && (
                <div>
                  <SampleBadge
                    kind={summary.invoice_id && isSample("invoices", summary.invoice_id) ? "invoices" : isSample("folios", bookingId) ? "folios" : "bookings"}
                    id={summary.invoice_id && isSample("invoices", summary.invoice_id) ? summary.invoice_id : bookingId}
                  />
                </div>
              )}
              <div className="ga-metrics">
                {Object.entries(summary)
                  .filter(([k]) => !HIDDEN_FOLIO_KEYS.has(k))
                  .map(([k, val]) => (
                    <div
                      key={k}
                      className={
                        k === "due"
                          ? "ga-metric-due"
                          : ["total", "received"].includes(k)
                            ? "ga-metric-accent"
                            : ""
                      }
                    >
                      <span>{labels(k)}</span>
                      <strong>{k === "status" ? <Status value={val} /> : format(k, val)}</strong>
                    </div>
                  ))}
              </div>

              {isIssued && summary.structured_available === false && (
                <div className="pms-banner warn" role="status">
                  <AlertCircle size={16} aria-hidden="true" />
                  <span>{summary.structured_note}</span>
                </div>
              )}

              {!isNotOpen && !isCancelled && (!isIssued || summary.structured_available === true) && (
                <div style={{ display: "grid", gap: "8px" }}>
                  <h3>{isIssued ? "Original Room & Service Charges" : "Room & Service Charges"}</h3>
                  <Table
                    headers={["Description", "Gross", "Discount", "Tax %", "Tax", "Total"]}
                    rows={chargeLines}
                    emptyText="No charges posted yet."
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
                </div>
              )}

              {summary.snapshot && (
                <div style={{ display: "grid", gap: "8px" }}>
                  <h3>Archived Statement Preview</h3>
                  <pre className="ga-invoice">{summary.snapshot}</pre>
                </div>
              )}

              <div style={{ display: "grid", gap: "8px" }}>
                <h3>Payment History &amp; Advance Receipts</h3>
                <Table
                  headers={["Receipt #", "Method", "Amount", "Reference", "Date", "Refunded", ...(isAdmin && !isIssued ? ["Action"] : [])]}
                  rows={payments}
                  emptyText="No payments recorded for this reservation yet."
                  render={(p) => (
                    <tr key={p.payment_id}>
                      <td>
                        #{p.payment_id}
                        <div><SampleBadge kind="payments" id={p.payment_id} /></div>
                      </td>
                      <td>{labels(p.payment_method)}</td>
                      <td>
                        <strong>{money(Number(p.amount))}</strong>
                      </td>
                      <td>{p.transaction_id}</td>
                      <td>{format("payment_date", p.payment_date)}</td>
                      <td>{money(Number(p.refunded))}</td>
                      {isAdmin && !isIssued && (
                        <td>
                          <button
                            type="button"
                            className="gx-link"
                            disabled={busy}
                            onClick={() => {
                              setRefundTarget(p);
                              openActionModal("refund");
                            }}
                          >
                            Record refund
                          </button>
                        </td>
                      )}
                    </tr>
                  )}
                />
              </div>
            </>
          ) : null}
        </section>
      )}

      {/* TAB 3: INVOICE HISTORY */}
      {tab === "invoices" && (
        <section className="pms-panel" style={{ display: "grid", gap: "16px" }}>
          <div className="pms-toolbar" style={{ marginBottom: 0 }}>
            <Field title="Search persisted invoices">
              <input
                value={invoiceHistory.filters.q}
                onChange={(e) => invoiceHistory.updateFilter({ q: e.target.value })}
                placeholder="Guest name, phone, invoice #, room, or booking #"
              />
            </Field>
            <Field title="Stay timeframe">
              <select
                value={invScope}
                onChange={(e) => {
                  const next = e.target.value;
                  setInvScope(next);
                  if (next === "all") {
                    invoiceHistory.updateFilter({ year: "", from: "", to: "" });
                  } else if (next === "year") {
                    invoiceHistory.updateFilter({ year: String(years[1] || hotelToday().slice(0, 4)), from: "", to: "" });
                  } else {
                    invoiceHistory.updateFilter({ year: "" });
                  }
                }}
              >
                <option value="all">All-time invoices</option>
                <option value="year">Filter by stay year</option>
                <option value="range">Custom stay date range</option>
              </select>
            </Field>
            {invScope === "year" && (
              <Field title="Year (overlapping stays)">
                <select
                  value={invoiceHistory.filters.year}
                  onChange={(e) => invoiceHistory.updateFilter({ year: e.target.value })}
                >
                  {years.map((y) => (
                    <option key={y} value={String(y)}>
                      {y}
                    </option>
                  ))}
                </select>
              </Field>
            )}
            {invScope === "range" && (
              <>
                <Field title="Stay overlaps from">
                  <input
                    type="date"
                    value={invoiceHistory.filters.from}
                    onChange={(e) => invoiceHistory.updateFilter({ from: e.target.value })}
                  />
                </Field>
                <Field title="Stay overlaps to">
                  <input
                    type="date"
                    value={invoiceHistory.filters.to}
                    onChange={(e) => invoiceHistory.updateFilter({ to: e.target.value })}
                  />
                </Field>
              </>
            )}
            <div className="pms-toolbar-end">
              <button
                type="button"
                className="gx-btn gx-outline"
                onClick={() => {
                  setInvScope("all");
                  invoiceHistory.resetFilters();
                }}
              >
                Reset filters
              </button>
            </div>
          </div>

          <p className="pms-note" style={{ margin: 0 }}>
            Retrieves original persisted invoices directly from PostgreSQL without recalculating historical rates or tax rules.
          </p>

          {invoiceHistory.error && (
            <div className="pms-banner error" role="alert">
              <AlertCircle size={16} aria-hidden="true" />
              <span>{invoiceHistory.error}</span>
            </div>
          )}

          {invoiceHistory.loading && !invoiceHistory.rows ? (
            <p className="pms-loading" role="status">
              Loading archived invoices…
            </p>
          ) : (
            <>
              <Table
                headers={["Invoice #", "Issue Date", "Reservation", "Guest & Phone", "Room", "Stay Dates", "Final Amount", "Actions"]}
                rows={invoices}
                emptyText="No finalized invoices match your search criteria."
                render={(f) => (
                  <tr key={f.booking_id}>
                    <td>
                      <strong>{f.invoice_number || `GA-${String(f.invoice_id).padStart(8, "0")}`}</strong>
                      <div><SampleBadge kind="invoices" id={f.invoice_id} /></div>
                    </td>
                    <td>{f.issued_at || "Recorded"}</td>
                    <td>#{f.booking_id}</td>
                    <td>
                      <div>{f.guest}</div>
                      {f.guest_phone && (
                        <div style={{ fontSize: "12px", color: "var(--muted)" }}>{f.guest_phone}</div>
                      )}
                    </td>
                    <td>Room {f.room_number}</td>
                    <td>
                      {formatDate(f.check_in)} – {formatDate(f.check_out)}
                    </td>
                    <td>
                      <strong>{money(Number(f.invoice_total ?? f.total_amount))}</strong>
                    </td>
                    <td>
                      <div className="pms-row-actions">
                        <button
                          type="button"
                          className="gx-link"
                          disabled={busy}
                          onClick={() => setPreviewTarget(f)}
                        >
                          <Eye size={13} aria-hidden="true" /> Preview &amp; Print
                        </button>
                        <button
                          type="button"
                          className="gx-btn gx-gold"
                          disabled={busy}
                          onClick={() => downloadPdf(f.booking_id)}
                        >
                          <Download size={13} aria-hidden="true" /> PDF
                        </button>
                      </div>
                    </td>
                  </tr>
                )}
              />
              <HistoryPager history={invoiceHistory} noun="invoices" />
            </>
          )}
        </section>
      )}

      {/* COMPACT MODAL: ADD SERVICE CHARGE */}
      {modal === "charge" && (
        <Modal title="Add Service Charge" onClose={() => setModal(null)}>
          <p className="pms-note" style={{ margin: 0 }}>
            Post food &amp; beverage, laundry, room service, extra bed, transportation, or other catalog services to checked-in reservation #{bookingId}.
          </p>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const fd = new FormData(e.currentTarget);
              postOp(
                "charge",
                { bookingId, serviceId: fd.get("serviceId"), quantity: fd.get("quantity") },
                null,
                null,
                "Service charge posted to folio."
              );
            }}
          >
            <Field title="Service item">
              <select name="serviceId" required>
                <option value="">Select service…</option>
                {activeCatalog.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name} ({s.category}) · {money(Number(s.price))}
                  </option>
                ))}
              </select>
            </Field>
            <Field title="Quantity">
              <input name="quantity" type="number" min="1" max="1000" defaultValue="1" required />
            </Field>
            <div className="ga-actions">
              <button className="gx-btn gx-gold" disabled={busy}>
                {busy ? "Posting…" : "Post charge"}
              </button>
              <button type="button" className="gx-btn gx-outline" onClick={() => setModal(null)}>
                Cancel
              </button>
            </div>
          </form>
        </Modal>
      )}

      {/* COMPACT MODAL: RECORD PAYMENT */}
      {modal === "payment" && (
        <Modal title="Record Payment Receipt" onClose={() => setModal(null)}>
          <p className="pms-note" style={{ margin: 0 }}>
            Record advance, partial, or final settlement payment for reservation #{bookingId}. Outstanding balance:{" "}
            <strong>{summary?.due != null ? money(Number(summary.due)) : "—"}</strong>
            {isDemo ? " · Simulated demo payment (no real financial transaction)." : ""}
          </p>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const fd = new FormData(e.currentTarget);
              postOp(
                "payment",
                {
                  bookingId,
                  method: fd.get("method"),
                  amount: fd.get("amount"),
                  reference: fd.get("reference"),
                },
                "Confirm Payment",
                `Record ${money(Number(fd.get("amount")))} via ${labels(fd.get("method"))} to reservation #${bookingId}?`,
                "Payment receipt recorded."
              );
            }}
          >
            <div className="pms-modal-grid">
              <Field title="Payment method">
                <select name="method" defaultValue="CASH" required>
                  {PAYMENT_METHODS.map((m) => (
                    <option key={m} value={m}>
                      {labels(m)}
                    </option>
                  ))}
                </select>
              </Field>
              <Field title="Amount (INR)">
                <input
                  name="amount"
                  type="number"
                  step="0.01"
                  min="0.01"
                  defaultValue={summary?.due > 0 ? String(summary.due) : ""}
                  required
                />
              </Field>
            </div>
            <Field title="Unique receipt / transaction reference">
              <input name="reference" defaultValue={defaults("AUTO_REF")} maxLength={100} required />
            </Field>
            <div className="ga-actions">
              <button className="gx-btn gx-gold" disabled={busy}>
                {busy ? "Recording…" : "Confirm payment"}
              </button>
              <button type="button" className="gx-btn gx-outline" onClick={() => setModal(null)}>
                Cancel
              </button>
            </div>
          </form>
        </Modal>
      )}

      {/* COMPACT MODAL: SET DISCOUNT (ADMIN) */}
      {modal === "discount" && isAdmin && (
        <Modal title="Set Folio Discount" onClose={() => setModal(null)}>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const fd = new FormData(e.currentTarget);
              postOp(
                "discount",
                { bookingId, amount: fd.get("amount"), reason: fd.get("reason") },
                "Confirm Folio Discount",
                `Apply a discount of ${money(Number(fd.get("amount")))} to reservation #${bookingId}?`,
                "Folio discount updated."
              );
            }}
          >
            <Field title="Discount amount (INR)">
              <input
                name="amount"
                type="number"
                step="0.01"
                min="0"
                defaultValue={String(summary?.discount ?? 0)}
                required
              />
            </Field>
            <Field title="Reason">
              <input name="reason" maxLength={240} required placeholder="Reason for discount" />
            </Field>
            <div className="ga-actions">
              <button className="gx-btn gx-gold" disabled={busy}>
                Apply discount
              </button>
              <button type="button" className="gx-btn gx-outline" onClick={() => setModal(null)}>
                Cancel
              </button>
            </div>
          </form>
        </Modal>
      )}

      {/* COMPACT MODAL: RECORD REFUND (ADMIN) */}
      {modal === "refund" && isAdmin && refundTarget && (
        <Modal title={`Record Refund · Receipt #${refundTarget.payment_id}`} onClose={() => setModal(null)}>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const fd = new FormData(e.currentTarget);
              postOp(
                "refund",
                {
                  paymentId: String(refundTarget.payment_id),
                  amount: fd.get("amount"),
                  reason: fd.get("reason"),
                },
                "Confirm Refund",
                `Record an irreversible refund of ${money(Number(fd.get("amount")))} against receipt #${refundTarget.payment_id}?`,
                "Refund recorded."
              );
            }}
          >
            <Field title="Refund amount (INR)">
              <input name="amount" type="number" step="0.01" min="0.01" required />
            </Field>
            <Field title="Reason">
              <input name="reason" maxLength={240} required placeholder="Reason for refund" />
            </Field>
            <div className="ga-actions">
              <button className="gx-btn gx-gold" disabled={busy}>
                Confirm refund
              </button>
              <button type="button" className="gx-btn gx-outline" onClick={() => setModal(null)}>
                Cancel
              </button>
            </div>
          </form>
        </Modal>
      )}

      {previewTarget && (
        <InvoicePreviewModal
          bookingId={previewTarget.booking_id}
          initialFolio={previewTarget}
          onClose={() => setPreviewTarget(null)}
        />
      )}

      {/* MODAL: ADMIN SERVICE CATALOG */}
      {modal === "catalog" && isAdmin && (
        <Modal title="Hotel Service Catalog" wide onClose={() => setModal(null)}>
          <p className="pms-note" style={{ margin: 0 }}>
            Configure billable services (Food &amp; Beverage, Laundry, Room Service, Extra Bed, Transportation, etc.).
          </p>
          <form
            key={editService?.id || "new"}
            onSubmit={(e) => {
              e.preventDefault();
              const fd = new FormData(e.currentTarget);
              postOp(
                "service-save",
                {
                  ...(editService?.id ? { id: String(editService.id) } : {}),
                  name: fd.get("name"),
                  category: fd.get("category"),
                  price: fd.get("price"),
                  taxPct: fd.get("taxPct"),
                  active: fd.get("active"),
                },
                null,
                null,
                "Service catalog updated."
              );
            }}
          >
            <div className="pms-modal-grid">
              <Field title="Service name">
                <input name="name" defaultValue={editService?.name || ""} required maxLength={120} />
              </Field>
              <Field title="Category">
                <input
                  name="category"
                  defaultValue={editService?.category || ""}
                  placeholder="Food & Beverage, Laundry, Transport…"
                  required
                  maxLength={60}
                />
              </Field>
              <Field title="Unit price (INR)">
                <input name="price" type="number" step="0.01" min="0" defaultValue={editService?.price ?? "0"} required />
              </Field>
              <Field title="Tax (%)">
                <input name="taxPct" type="number" step="0.01" min="0" defaultValue={editService?.tax_pct ?? "0"} required />
              </Field>
              <Field title="Active">
                <select name="active" defaultValue={String(editService?.active ?? true)}>
                  <option value="true">Yes</option>
                  <option value="false">No</option>
                </select>
              </Field>
            </div>
            <div className="ga-actions">
              <button className="gx-btn gx-gold" disabled={busy}>
                {editService ? "Update service" : "Add service"}
              </button>
              {editService && (
                <button type="button" className="gx-btn gx-outline" onClick={() => setEditService(null)}>
                  New item
                </button>
              )}
            </div>
          </form>

          <Table
            headers={["Service", "Category", "Price", "Tax", "Active", "Edit"]}
            rows={catalog}
            emptyText="No services configured yet."
            render={(s) => (
              <tr key={s.id}>
                <td>
                  {s.name}
                  <div><SampleBadge kind="services" id={s.id} /></div>
                </td>
                <td>{s.category}</td>
                <td>{money(Number(s.price))}</td>
                <td>{s.tax_pct}%</td>
                <td>
                  <Status value={s.active ? "ACTIVE" : "INACTIVE"} />
                </td>
                <td>
                  <button type="button" className="gx-link" onClick={() => setEditService(s)}>
                    Edit
                  </button>
                </td>
              </tr>
            )}
          />
        </Modal>
      )}

      <ConfirmDialog
        dialog={confirmState}
        busy={busy}
        onCancel={() => setConfirmState(null)}
        onConfirm={() => confirmState?.run?.()}
      />
    </>
  );
}

