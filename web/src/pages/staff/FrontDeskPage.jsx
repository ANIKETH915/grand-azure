import { useEffect, useRef, useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { CalendarPlus, RefreshCw, Receipt, X, List, CalendarDays, History, Eye, Download, FileText, AlertCircle } from "lucide-react";
import { money, label } from "../../services/apiClient.js";
import { useSession } from "../../context/SessionContext.jsx";
import { hotelToday, nextDay } from "../../utils/stay.js";
import { formatDate } from "../../utils/displayDate.js";
import { saveBlob } from "../../utils/reportExport.js";
import { Head, Field, Status, Table, Feedback, SnapshotNote, HistoryPager, ConfirmDialog, SampleBadge } from "../../components/staff/WorkspaceUI.jsx";
import { InvoicePreviewModal } from "../../components/staff/InvoicePreviewModal.jsx";
import { useMutation } from "../../hooks/useMutation.js";
import { useSnapshot, useNames } from "../../hooks/useSnapshot.js";
import { useFolioHistory, buildYearOptions } from "../../hooks/useFolioHistory.js";
import { NewReservation } from "./NewReservationPage.jsx";

export function FrontDesk({ initialTab = "reservations", initialNewBooking = false }) {
  const { call } = useSession();
  const location = useLocation();
  const navigate = useNavigate();
  const data = useSnapshot("/bookings", true, true);
  const names = useNames();
  const m = useMutation();

  const urlParams = new URLSearchParams(location.search);
  const wantsNew = initialNewBooking || urlParams.get("new") === "1" || Boolean(urlParams.get("guest"));
  const initialBookingId = Number(urlParams.get("booking")) || null;
  const requestedTab = urlParams.get("tab") || initialTab;

  const [tab, setTab] = useState(requestedTab);
  const [showNew, setShowNew] = useState(wantsNew);
  const [query, setQuery] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [viewMode, setViewMode] = useState("list");
  const [detail, setDetail] = useState(initialBookingId);
  const [edit, setEdit] = useState(null);
  const [editError, setEditError] = useState("");
  const [confirmState, setConfirmState] = useState(null);
  const [pdfError, setPdfError] = useState("");
  const pdfLock = useRef(false);

  // Stay History server-side retrieval state
  const [histScope, setHistScope] = useState("all"); // 'all' | 'year' | 'range'
  const [showExactDates, setShowExactDates] = useState(false);
  const [historyDetail, setHistoryDetail] = useState(null);
  const [invoiceModal, setInvoiceModal] = useState(null);
  const history = useFolioHistory({ enabled: tab === "history", pageSize: 20 });
  const years = buildYearOptions(12);

  useEffect(() => {
    const p = new URLSearchParams(location.search);
    if (initialNewBooking || p.get("new") === "1" || p.get("guest")) {
      setShowNew(true);
    }
    const qTab = p.get("tab");
    if (qTab) setTab(qTab);
    const qBooking = Number(p.get("booking")) || null;
    if (qBooking) setDetail(qBooking);
  }, [location.search, initialNewBooking]);

  const today = hotelToday();
  const all = data.rows || [];

  const arrivalsList = all.filter((b) => b.bookingStatus === "CONFIRMED" && b.checkIn <= today);
  const inHouseList = all.filter((b) => b.bookingStatus === "CHECKED_IN");
  const departuresList = all.filter((b) => b.bookingStatus === "CHECKED_IN" && b.checkOut <= today);

  const tabBase =
    tab === "arrivals"
      ? arrivalsList
      : tab === "inhouse"
        ? inHouseList
        : tab === "departures"
          ? departuresList
          : all;

  const rows = tabBase.filter((b) => {
    if (tab === "reservations") {
      if (statusFilter && b.bookingStatus !== statusFilter) return false;
      if (from && b.checkIn < from) return false;
      if (to && b.checkIn > to) return false;
    }
    if (!query.trim()) return true;
    return [b.bookingId, names.guest(b.customerId), names.room(b.roomId)].some((x) =>
      String(x).toLowerCase().includes(query.toLowerCase())
    );
  });

  const selected = rows.find((b) => b.bookingId === detail);

  const calStart = from || today;
  const calDays = [calStart];
  for (let i = 1; i < 14; i++) calDays.push(nextDay(calDays[i - 1]));

  function action(b, verb) {
    const title = label(verb.replaceAll("-", "_")) + " reservation #" + b.bookingId;
    const message =
      verb === "cancel"
        ? "Cancel this reservation? This releases the room back to available inventory."
        : verb === "check-out"
          ? "Complete guest check-out for Room " + names.room(b.roomId) + " and create a housekeeping task?"
          : "Confirm " + label(verb.replaceAll("-", "_")).toLowerCase() + " for reservation #" + b.bookingId + "?";
    setConfirmState({
      title,
      message,
      confirmLabel: label(verb.replaceAll("-", "_")),
      run: () =>
        m.run("/bookings/" + b.bookingId + "/" + verb, { method: "POST" }, () => {
          data.reload();
          setDetail(null);
          setConfirmState(null);
        }),
    });
  }

  async function downloadInvoicePdf(bookingId) {
    if (pdfLock.current) return;
    pdfLock.current = true;
    setPdfError("");
    try {
      const res = await call(`/operations/invoice/${encodeURIComponent(bookingId)}`);
      const bytes = Uint8Array.from(atob(res.pdf), (c) => c.charCodeAt(0));
      saveBlob(new Blob([bytes], { type: "application/pdf" }), res.filename);
    } catch (e) {
      setPdfError(e.message || "Unable to download the invoice PDF.");
    } finally {
      pdfLock.current = false;
    }
  }

  function saveEdit(e) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    const checkIn = String(f.get("checkIn") || "");
    const checkOut = String(f.get("checkOut") || "");
    if (!checkIn || !checkOut || checkOut <= checkIn) {
      setEditError("Check-out date must be after the check-in date.");
      return;
    }
    setEditError("");
    m.run(
      "/bookings/" + edit.bookingId,
      {
        method: "PUT",
        body: {
          checkIn,
          checkOut,
          guestCount: Number(f.get("guestCount")),
        },
      },
      () => {
        setEdit(null);
        data.reload();
      }
    );
  }

  return (
    <>
      <Head
        title={showNew ? "New Reservation" : "Front Desk"}
        actions={
          showNew ? (
            <button
              type="button"
              className="gx-btn gx-outline"
              onClick={() => {
                setShowNew(false);
                if (location.pathname !== "/staff/front-desk") navigate("/staff/front-desk");
              }}
            >
              <X size={15} aria-hidden="true" /> Return to Front Desk
            </button>
          ) : (
            <>
              <button
                type="button"
                className="gx-btn gx-gold"
                onClick={() => setShowNew(true)}
              >
                <CalendarPlus size={15} aria-hidden="true" />
                New Reservation
              </button>
              <button type="button" className="gx-btn gx-outline" onClick={data.reload}>
                <RefreshCw size={14} aria-hidden="true" /> Refresh
              </button>
            </>
          )
        }
      >
        {showNew
          ? "Four-step booking workflow with guest lookup, live availability, and room recommendations."
          : `Operational date ${formatDate(today)} · Reservations, arrivals, in-house stays, departures, and guided room booking.`}
      </Head>

      {showNew ? (
        <NewReservation
          onClose={() => setShowNew(false)}
          onCreated={() => {
            data.reload();
          }}
          onViewReservation={(booking) => {
            setShowNew(false);
            setTab("reservations");
            setDetail(booking.bookingId);
            data.reload();
          }}
        />
      ) : (
        <>
          <div className="pms-toolbar">
            <div className="pms-tabs" role="tablist" aria-label="Front desk views">
              {[
                ["reservations", "Reservations", all.length],
                ["arrivals", "Arrivals", arrivalsList.length],
                ["inhouse", "In-house", inHouseList.length],
                ["departures", "Departures", departuresList.length],
                ["history", "Stay History", history.total],
              ].map(([id, name, count]) => (
                <button
                  key={id}
                  type="button"
                  role="tab"
                  aria-selected={tab === id}
                  className={"pms-tab" + (tab === id ? " active" : "")}
                  onClick={() => {
                    setTab(id);
                    setDetail(null);
                    setHistoryDetail(null);
                    setEdit(null);
                  }}
                >
                  {id === "history" && <History size={14} aria-hidden="true" />}
                  <span>{name}</span>
                  <span className="pms-tab-count">
                    {id === "history" ? (count ?? "All") : data.rows ? count : "—"}
                  </span>
                </button>
              ))}
            </div>

            {tab === "reservations" && (
              <div className="pms-toolbar-end">
                <div className="pms-tabs" role="group" aria-label="Display mode">
                  <button
                    type="button"
                    className={"pms-tab" + (viewMode === "list" ? " active" : "")}
                    onClick={() => setViewMode("list")}
                  >
                    <List size={14} aria-hidden="true" /> List
                  </button>
                  <button
                    type="button"
                    className={"pms-tab" + (viewMode === "calendar" ? " active" : "")}
                    onClick={() => setViewMode("calendar")}
                  >
                    <CalendarDays size={14} aria-hidden="true" /> Calendar
                  </button>
                </div>
              </div>
            )}
          </div>

          {tab === "history" ? (
            <>
              <div className="pms-toolbar">
                <Field title="Search stay history">
                  <input
                    value={history.filters.q}
                    onChange={(e) => history.updateFilter({ q: e.target.value })}
                    placeholder="Guest name, phone, room, or booking #"
                  />
                </Field>
                <Field title="Stay status">
                  <select
                    value={history.filters.status}
                    onChange={(e) => history.updateFilter({ status: e.target.value })}
                  >
                    <option value="">All stays</option>
                    <option value="CHECKED_OUT">Completed (Checked out)</option>
                    <option value="CONFIRMED">Confirmed</option>
                    <option value="CHECKED_IN">Checked in</option>
                    <option value="CANCELLED">Cancelled</option>
                  </select>
                </Field>
                <Field title="Timeframe">
                  <select
                    value={histScope}
                    onChange={(e) => {
                      const next = e.target.value;
                      setHistScope(next);
                      if (next === "all") {
                        history.updateFilter({ year: "", from: "", to: "" });
                      } else if (next === "year") {
                        history.updateFilter({ year: String(years[1] || hotelToday().slice(0, 4)), from: "", to: "" });
                      } else {
                        history.updateFilter({ year: "" });
                      }
                    }}
                  >
                    <option value="all">All-time records</option>
                    <option value="year">Filter by year</option>
                    <option value="range">Custom date range</option>
                  </select>
                </Field>
                {histScope === "year" && (
                  <Field title="Year (overlapping stays)">
                    <select
                      value={history.filters.year}
                      onChange={(e) => history.updateFilter({ year: e.target.value })}
                    >
                      {years.map((y) => (
                        <option key={y} value={String(y)}>
                          {y}
                        </option>
                      ))}
                    </select>
                  </Field>
                )}
                {histScope === "range" && (
                  <>
                    <Field title="Overlaps from">
                      <input
                        type="date"
                        value={history.filters.from}
                        onChange={(e) => history.updateFilter({ from: e.target.value })}
                      />
                    </Field>
                    <Field title="Overlaps to">
                      <input
                        type="date"
                        value={history.filters.to}
                        onChange={(e) => history.updateFilter({ to: e.target.value })}
                      />
                    </Field>
                  </>
                )}
                <div className="pms-toolbar-end" style={{ display: "flex", gap: "8px", flexWrap: "wrap" }}>
                  <button
                    type="button"
                    className="gx-btn gx-outline"
                    onClick={() => setShowExactDates((v) => !v)}
                  >
                    {showExactDates ? "Hide exact dates" : "Exact check-in / check-out"}
                  </button>
                  <button
                    type="button"
                    className="gx-btn gx-outline"
                    onClick={() => {
                      setHistScope("all");
                      setShowExactDates(false);
                      setHistoryDetail(null);
                      history.resetFilters();
                    }}
                  >
                    Reset filters
                  </button>
                </div>
              </div>

              {showExactDates && (
                <div className="pms-toolbar">
                  <Field title="Exact check-in date">
                    <input
                      type="date"
                      value={history.filters.checkIn}
                      onChange={(e) => history.updateFilter({ checkIn: e.target.value })}
                    />
                  </Field>
                  <Field title="Exact check-out date">
                    <input
                      type="date"
                      value={history.filters.checkOut}
                      onChange={(e) => history.updateFilter({ checkOut: e.target.value })}
                    />
                  </Field>
                </div>
              )}

              <p className="pms-note" style={{ marginTop: "-6px" }}>
                Searches all historical stays stored in the property database with server-side pagination. Year and custom ranges include multi-month or multi-year stays overlapping your dates.
              </p>

              {pdfError && (
                <div className="pms-banner error" role="alert">
                  <AlertCircle size={16} aria-hidden="true" />
                  <span>{pdfError}</span>
                </div>
              )}

              {history.error && (
                <div className="pms-banner error" role="alert">
                  <span>{history.error}</span>
                  <button type="button" className="gx-link" onClick={history.reload}>
                    Retry
                  </button>
                </div>
              )}

              <div className={"pms-detail-grid" + (historyDetail ? " has-detail" : "")}>
                <section className="pms-panel">
                  {history.loading && !history.rows ? (
                    <p className="pms-loading" role="status">
                      Loading historical stays…
                    </p>
                  ) : (
                    history.rows && (
                      <>
                        <Table
                          headers={["Booking", "Guest & Phone", "Room", "Stay Dates", "Total", "Status", "Invoice", "Actions"]}
                          rows={history.rows}
                          emptyText="No historical stays match these search criteria."
                          render={(b) => (
                            <tr key={b.booking_id}>
                              <td>
                                <strong>#{b.booking_id}</strong>
                                <div><SampleBadge kind="bookings" id={b.booking_id} /></div>
                              </td>
                              <td>
                                <div>{b.guest}</div>
                                <div style={{ fontSize: "12px", color: "var(--muted)" }}>
                                  {b.guest_phone || "No phone"}
                                </div>
                              </td>
                              <td>
                                <div>Room {b.room_number}</div>
                                <div style={{ fontSize: "12px", color: "var(--muted)" }}>
                                  {label(b.room_type)}
                                </div>
                              </td>
                              <td>
                                {formatDate(b.check_in)} – {formatDate(b.check_out)}
                              </td>
                              <td>{money(Number(b.invoice_total ?? b.total_amount))}</td>
                              <td>
                                <Status value={b.booking_status} />
                              </td>
                              <td>
                                {b.invoice_id ? (
                                  <button
                                    type="button"
                                    className="gx-link"
                                    onClick={() => setInvoiceModal(b)}
                                  >
                                    <FileText size={13} aria-hidden="true" />{" "}
                                    {b.invoice_number || `GA-${String(b.invoice_id).padStart(8, "0")}`}
                                  </button>
                                ) : (
                                  <span style={{ color: "var(--muted)", fontSize: "12px" }}>Not issued</span>
                                )}
                              </td>
                              <td>
                                <div className="pms-row-actions">
                                  <button type="button" className="gx-link" onClick={() => setHistoryDetail(b)}>
                                    Details
                                  </button>
                                  {b.invoice_id && (
                                    <button
                                      type="button"
                                      className="gx-link"
                                      onClick={() => downloadInvoicePdf(b.booking_id)}
                                    >
                                      <Download size={13} aria-hidden="true" /> PDF
                                    </button>
                                  )}
                                  <Link className="gx-link" to={"/staff/billing?booking=" + b.booking_id}>
                                    Folio
                                  </Link>
                                </div>
                              </td>
                            </tr>
                          )}
                        />
                        <HistoryPager history={history} noun="stays" />
                      </>
                    )
                  )}
                </section>

                {historyDetail && (
                  <aside className="pms-panel pms-detail">
                    <div className="pms-section-head" style={{ marginBottom: 0 }}>
                      <div>
                        <h2>Stay #{historyDetail.booking_id}</h2>
                        <SampleBadge kind="bookings" id={historyDetail.booking_id} />
                      </div>
                      <button
                        type="button"
                        className="icon-button"
                        aria-label="Close stay details"
                        onClick={() => setHistoryDetail(null)}
                      >
                        <X size={16} />
                      </button>
                    </div>
                    <dl className="pms-dl">
                      <dt>Guest</dt>
                      <dd>{historyDetail.guest}</dd>
                      <dt>Phone</dt>
                      <dd>{historyDetail.guest_phone || "Not provided"}</dd>
                      <dt>Room</dt>
                      <dd>
                        Room {historyDetail.room_number} ({label(historyDetail.room_type)})
                      </dd>
                      <dt>Stay dates</dt>
                      <dd>
                        {formatDate(historyDetail.check_in)} – {formatDate(historyDetail.check_out)}
                      </dd>
                      <dt>Guests</dt>
                      <dd>{historyDetail.guest_count}</dd>
                      <dt>Locked nightly rate</dt>
                      <dd>{money(Number(historyDetail.nightly_rate))}</dd>
                      <dt>Stay total</dt>
                      <dd>{money(Number(historyDetail.invoice_total ?? historyDetail.total_amount))}</dd>
                      <dt>Stay status</dt>
                      <dd>
                        <Status value={historyDetail.booking_status} />
                      </dd>
                      <dt>Payment status</dt>
                      <dd>
                        <Status value={historyDetail.payment_status} />
                      </dd>
                      {historyDetail.invoice_id && (
                        <>
                          <dt>Original invoice</dt>
                          <dd>{historyDetail.invoice_number}</dd>
                          <dt>Issued date</dt>
                          <dd>{historyDetail.issued_at || "Recorded on invoice"}</dd>
                        </>
                      )}
                    </dl>
                    {historyDetail.invoice_id && (
                      <button
                        type="button"
                        className="gx-btn gx-gold"
                        onClick={() => setInvoiceModal(historyDetail)}
                      >
                        <Eye size={15} aria-hidden="true" /> Preview &amp; Print Invoice
                      </button>
                    )}
                    <Link to={"/staff/billing?booking=" + historyDetail.booking_id} className="gx-btn gx-outline">
                      <Receipt size={15} aria-hidden="true" /> Open Guest Folio
                    </Link>
                  </aside>
                )}
              </div>
            </>
          ) : (
            <>
          <div className="pms-toolbar">
            <Field title="Search guest, room, or reference">
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Search reservations…"
              />
            </Field>
            {tab === "reservations" && (
              <>
                <Field title="Check-in from">
                  <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
                </Field>
                <Field title="Check-in to">
                  <input type="date" value={to} onChange={(e) => setTo(e.target.value)} />
                </Field>
                <Field title="Status">
                  <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
                    <option value="">All statuses</option>
                    {["CONFIRMED", "CHECKED_IN", "CHECKED_OUT", "CANCELLED"].map((s) => (
                      <option key={s} value={s}>
                        {label(s)}
                      </option>
                    ))}
                  </select>
                </Field>
              </>
            )}
          </div>

          {edit && (
            <form className="pms-form" key={edit.bookingId} onSubmit={saveEdit}>
              <h2>Modify Reservation #{edit.bookingId}</h2>
              {editError && (
                <div className="pms-banner error" role="alert" style={{ gridColumn: "1 / -1" }}>
                  <AlertCircle size={16} aria-hidden="true" />
                  <span>{editError}</span>
                </div>
              )}
              <Field title="Check-in">
                <input name="checkIn" type="date" min={today} defaultValue={edit.checkIn} required />
              </Field>
              <Field title="Check-out">
                <input name="checkOut" type="date" min={nextDay(today)} defaultValue={edit.checkOut} required />
              </Field>
              <Field title="Guests">
                <input name="guestCount" type="number" min="1" max="20" defaultValue={edit.guestCount} required />
              </Field>
              <div className="gx-actions">
                <button className="gx-btn gx-gold" disabled={m.busy}>
                  Save changes
                </button>
                <button type="button" className="gx-btn gx-outline" onClick={() => setEdit(null)}>
                  Cancel
                </button>
              </div>
            </form>
          )}

          <SnapshotNote data={data} />
          <Feedback m={m} />

          <div className={"pms-detail-grid" + (selected ? " has-detail" : "")}>
            <section className="pms-panel">
              {tab === "reservations" && viewMode === "calendar" && data.rows ? (
                <div className="ga-calendar" tabIndex={0}>
                  <div
                    className="ga-calendar-grid"
                    style={{ gridTemplateColumns: `175px repeat(${calDays.length}, minmax(56px, 1fr))` }}
                  >
                    <strong>Room / Stay</strong>
                    {calDays.map((d) => (
                      <strong key={d}>
                        {d.slice(8)}/{d.slice(5, 7)}
                      </strong>
                    ))}
                    {rows.map((b) => (
                      <div className="ga-calendar-row" key={b.bookingId}>
                        <span>
                          {names.room(b.roomId)} · #{b.bookingId}
                        </span>
                        {calDays.map((d) => {
                          const active = d >= b.checkIn && d < b.checkOut;
                          return (
                            <button
                              type="button"
                              key={d}
                              title={`${names.guest(b.customerId)} · ${label(b.bookingStatus)}`}
                              aria-label={`${names.guest(b.customerId)} ${d}`}
                              disabled={!active}
                              className={
                                active ? "ga-stay" + (detail === b.bookingId ? " ga-selected" : "") : ""
                              }
                              onClick={() => setDetail(b.bookingId)}
                            >
                              {active ? "•" : ""}
                            </button>
                          );
                        })}
                      </div>
                    ))}
                  </div>
                </div>
              ) : (
                data.rows && (
                  <Table
                    headers={["Reference", "Guest", "Room", "Stay Dates", "Total", "Status", "Payment", "Actions"]}
                    rows={rows}
                    emptyText="No reservations match this view."
                    render={(b) => {
                      const editable =
                        b.bookingStatus === "CONFIRMED" &&
                        b.paymentStatus === "PENDING" &&
                        b.checkIn >= today;
                      return (
                        <tr key={b.bookingId}>
                          <td>
                            <strong>#{b.bookingId}</strong>
                            <div><SampleBadge kind="bookings" id={b.bookingId} /></div>
                          </td>
                          <td>{names.guest(b.customerId)}</td>
                          <td>{names.room(b.roomId)}</td>
                          <td>
                            {formatDate(b.checkIn)} – {formatDate(b.checkOut)}
                          </td>
                          <td>{money(b.totalAmount)}</td>
                          <td>
                            <Status value={b.bookingStatus} />
                          </td>
                          <td>
                            <Status value={b.paymentStatus} />
                          </td>
                          <td>
                            <div className="pms-row-actions">
                              <button type="button" className="gx-link" onClick={() => setDetail(b.bookingId)}>
                                Details
                              </button>
                              {editable && (
                                <button type="button" className="gx-link" disabled={m.busy} onClick={() => setEdit(b)}>
                                  Modify
                                </button>
                              )}
                              {b.bookingStatus === "CONFIRMED" &&
                                ["PENDING", "REFUNDED"].includes(b.paymentStatus) && (
                                  <button
                                    type="button"
                                    className="gx-link"
                                    disabled={m.busy}
                                    onClick={() => action(b, "cancel")}
                                  >
                                    Cancel
                                  </button>
                                )}
                              <Link className="gx-link" to={"/staff/billing?booking=" + b.bookingId}>
                                Billing
                              </Link>
                              {b.bookingStatus === "CONFIRMED" && b.checkIn === today && (
                                <button
                                  type="button"
                                  className="gx-btn gx-gold"
                                  disabled={m.busy}
                                  onClick={() => action(b, "check-in")}
                                >
                                  Check in
                                </button>
                              )}
                              {b.bookingStatus === "CHECKED_IN" && b.checkOut <= today && (
                                <button
                                  type="button"
                                  className="gx-btn gx-gold"
                                  disabled={m.busy}
                                  onClick={() => action(b, "check-out")}
                                >
                                  Check out
                                </button>
                              )}
                              {b.bookingStatus === "CONFIRMED" && b.checkIn < today && (
                                <span className="pms-pill bad">Overdue</span>
                              )}
                            </div>
                          </td>
                        </tr>
                      );
                    }}
                  />
                )
              )}
            </section>

            {selected && (
              <aside className="pms-panel pms-detail">
                <div className="pms-section-head" style={{ marginBottom: 0 }}>
                  <div>
                    <h2>Stay #{selected.bookingId}</h2>
                    <SampleBadge kind="bookings" id={selected.bookingId} />
                  </div>
                  <button
                    type="button"
                    className="icon-button"
                    aria-label="Close details"
                    onClick={() => setDetail(null)}
                  >
                    <X size={16} />
                  </button>
                </div>
                <dl className="pms-dl">
                  <dt>Guest</dt>
                  <dd>{names.guest(selected.customerId)}</dd>
                  <dt>Room</dt>
                  <dd>{names.room(selected.roomId)}</dd>
                  <dt>Stay dates</dt>
                  <dd>
                    {formatDate(selected.checkIn)} – {formatDate(selected.checkOut)}
                  </dd>
                  <dt>Guests</dt>
                  <dd>{selected.guestCount}</dd>
                  <dt>Total</dt>
                  <dd>{money(selected.totalAmount)}</dd>
                  <dt>Stay status</dt>
                  <dd>
                    <Status value={selected.bookingStatus} />
                  </dd>
                  <dt>Payment</dt>
                  <dd>
                    <Status value={selected.paymentStatus} />
                  </dd>
                </dl>
                <Link to={"/staff/billing?booking=" + selected.bookingId} className="gx-btn gx-gold">
                  <Receipt size={15} aria-hidden="true" /> Open Guest Folio &amp; Checkout
                </Link>
              </aside>
            )}
          </div>
            </>
          )}
        </>
      )}

      <ConfirmDialog
        dialog={confirmState}
        busy={m.busy}
        onCancel={() => setConfirmState(null)}
        onConfirm={() => confirmState?.run?.()}
      />

      {invoiceModal && (
        <InvoicePreviewModal
          bookingId={invoiceModal.booking_id}
          initialFolio={invoiceModal}
          onClose={() => setInvoiceModal(null)}
        />
      )}
    </>
  );
}
