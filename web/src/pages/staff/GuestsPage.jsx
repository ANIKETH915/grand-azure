import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { UserPlus, X, Mail, Phone, MapPin, CalendarPlus, Eye } from "lucide-react";
import { money, label } from "../../services/apiClient.js";
import { formatDate } from "../../utils/displayDate.js";
import { Head, Field, Status, PageState, Pager, HistoryPager, Table, Feedback, SampleBadge } from "../../components/staff/WorkspaceUI.jsx";
import { InvoicePreviewModal } from "../../components/staff/InvoicePreviewModal.jsx";
import { usePage } from "../../hooks/usePage.js";
import { useMutation } from "../../hooks/useMutation.js";
import { useFolioHistory, buildYearOptions } from "../../hooks/useFolioHistory.js";

export function Guests() {
  const [search, setSearch] = useState("");
  const [serverSearch, setServerSearch] = useState("");
  useEffect(() => {
    const t = setTimeout(() => setServerSearch(search), 220);
    return () => clearTimeout(t);
  }, [search]);

  const page = usePage("/guests", { q: serverSearch });
  const m = useMutation();
  const [show, setShow] = useState(false);
  const [editing, setEditing] = useState(null);
  const [selected, setSelected] = useState(null);
  const [invoiceModal, setInvoiceModal] = useState(null);

  const guestHistory = useFolioHistory({
    enabled: Boolean(selected),
    pageSize: 10,
    fixed: selected ? { customerId: selected.customerId } : {},
  });
  const years = buildYearOptions(12);
  const rows = page.rows || [];

  function create(e) {
    e.preventDefault();
    const form = e.currentTarget;
    const f = new FormData(form);
    m.run(
      editing ? "/guests/" + editing.customerId : "/guests",
      {
        method: editing ? "PUT" : "POST",
        body: {
          fullName: f.get("fullName").trim(),
          email: f.get("email").trim(),
          phone: f.get("phone").trim() || null,
          address: f.get("address").trim() || null,
        },
      },
      (data) => {
        form.reset();
        setShow(false);
        setEditing(null);
        if (selected?.customerId === data.customerId) setSelected(data);
        page.reload();
      }
    );
  }

  return (
    <>
      <Head
        title="Guest Directory"
        actions={
          <button
            type="button"
            className="gx-btn gx-gold"
            onClick={() => {
              setEditing(null);
              setShow((v) => !v);
            }}
          >
            <UserPlus size={15} aria-hidden="true" /> {show ? "Close form" : "Add guest"}
          </button>
        }
      >
        Register and maintain hotel guest profiles and stay history.
      </Head>

      <div className="pms-toolbar">
        <Field title="Search guest directory">
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Name, email or phone"
          />
        </Field>
      </div>

      {show && (
        <form className="pms-form" key={editing?.customerId || "new"} onSubmit={create}>
          <h2>{editing ? "Update Guest Details" : "Register New Guest"}</h2>
          <Field title="Full name">
            <input name="fullName" required maxLength={120} defaultValue={editing?.fullName || ""} />
          </Field>
          <Field title="Email address">
            <input name="email" type="email" required maxLength={254} defaultValue={editing?.email || ""} />
          </Field>
          <Field title="Phone (optional)">
            <input
              name="phone"
              type="tel"
              maxLength={32}
              placeholder="+91"
              defaultValue={editing?.phone || ""}
            />
          </Field>
          <Field title="Address (optional)">
            <input name="address" maxLength={500} defaultValue={editing?.address || ""} />
          </Field>
          <div className="gx-actions">
            <button className="gx-btn gx-gold" disabled={m.busy}>
              Save guest
            </button>
            <button
              type="button"
              className="gx-btn gx-outline"
              onClick={() => {
                setShow(false);
                setEditing(null);
              }}
            >
              Cancel
            </button>
          </div>
        </form>
      )}

      <Feedback m={m} />
      <PageState page={page} />

      <div className={"pms-detail-grid" + (selected ? " has-detail" : "")}>
        <section className="pms-panel">
          {page.rows && (
            <Table
              headers={["Guest", "Contact", "Actions"]}
              rows={rows}
              emptyText="No guests match your search."
              render={(g) => (
                <tr key={g.customerId}>
                  <td>
                    <strong>{g.fullName}</strong>
                    {g.address && <div style={{ fontSize: "12px", color: "var(--muted)" }}>{g.address}</div>}
                    <div><SampleBadge kind="guests" id={g.customerId} /></div>
                  </td>
                  <td>
                    <div>{g.email}</div>
                    <div style={{ fontSize: "12px", color: "var(--muted)" }}>{g.phone || "No phone"}</div>
                  </td>
                  <td>
                    <div className="pms-row-actions">
                      <button type="button" className="gx-link" onClick={() => setSelected(g)}>
                        Profile &amp; stays
                      </button>
                      <button
                        type="button"
                        className="gx-link"
                        onClick={() => {
                          setEditing(g);
                          setShow(true);
                        }}
                      >
                        Edit
                      </button>
                      <Link className="gx-btn gx-outline" to={"/staff/front-desk?new=1&guest=" + g.customerId}>
                        <CalendarPlus size={13} aria-hidden="true" /> Reserve
                      </Link>
                    </div>
                  </td>
                </tr>
              )}
            />
          )}
          <Pager page={page} />
        </section>

        {selected && (
          <aside className="pms-panel pms-detail">
            <div className="pms-section-head" style={{ marginBottom: 0 }}>
              <div>
                <h2>{selected.fullName}</h2>
                <p>Guest Profile</p>
                <SampleBadge kind="guests" id={selected.customerId} />
              </div>
              <button
                type="button"
                className="icon-button"
                aria-label="Close details"
                onClick={() => setSelected(null)}
              >
                <X size={16} />
              </button>
            </div>

            <div style={{ display: "grid", gap: "8px", fontSize: "13px" }}>
              <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
                <Mail size={14} style={{ color: "var(--muted)", flex: "none" }} aria-hidden="true" />
                <span>{selected.email}</span>
              </div>
              <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
                <Phone size={14} style={{ color: "var(--muted)", flex: "none" }} aria-hidden="true" />
                <span>{selected.phone || "Not provided"}</span>
              </div>
              <div style={{ display: "flex", alignItems: "center", gap: "8px" }}>
                <MapPin size={14} style={{ color: "var(--muted)", flex: "none" }} aria-hidden="true" />
                <span>{selected.address || "Not provided"}</span>
              </div>
            </div>

            <Link className="gx-btn gx-gold" to={"/staff/front-desk?new=1&guest=" + selected.customerId}>
              <CalendarPlus size={15} aria-hidden="true" /> New reservation for guest
            </Link>

            <div style={{ display: "grid", gap: "10px" }}>
              <div className="pms-section-head" style={{ marginBottom: 0 }}>
                <h3>Complete Stay History</h3>
                {guestHistory.total != null && (
                  <span className="pms-note" style={{ margin: 0 }}>
                    {guestHistory.total} {guestHistory.total === 1 ? "stay" : "stays"}
                  </span>
                )}
              </div>

              <div className="pms-toolbar" style={{ marginBottom: 0 }}>
                <Field title="Year">
                  <select
                    value={guestHistory.filters.year}
                    onChange={(e) => guestHistory.updateFilter({ year: e.target.value })}
                  >
                    <option value="">All years (all-time)</option>
                    {years.map((y) => (
                      <option key={y} value={String(y)}>
                        {y}
                      </option>
                    ))}
                  </select>
                </Field>
                <Field title="Stay status">
                  <select
                    value={guestHistory.filters.status}
                    onChange={(e) => guestHistory.updateFilter({ status: e.target.value })}
                  >
                    <option value="">All statuses</option>
                    <option value="CHECKED_OUT">Completed (Checked out)</option>
                    <option value="CONFIRMED">Confirmed</option>
                    <option value="CHECKED_IN">Checked in</option>
                    <option value="CANCELLED">Cancelled</option>
                  </select>
                </Field>
              </div>

              {guestHistory.error && (
                <div className="pms-banner error" role="alert">
                  <span>{guestHistory.error}</span>
                </div>
              )}

              {guestHistory.loading && !guestHistory.rows ? (
                <p className="pms-loading" role="status">
                  Loading stay history…
                </p>
              ) : (
                guestHistory.rows && (
                  <>
                    <Table
                      headers={["Stay", "Room", "Dates", "Total", "Status", "Invoice"]}
                      rows={guestHistory.rows}
                      emptyText="No historical stays match these filters."
                      render={(b) => (
                        <tr key={b.booking_id}>
                          <td>
                            #{b.booking_id}
                            <div><SampleBadge kind="bookings" id={b.booking_id} /></div>
                          </td>
                          <td>Room {b.room_number}</td>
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
                                <Eye size={13} aria-hidden="true" /> {b.invoice_number || `GA-${String(b.invoice_id).padStart(8, "0")}`}
                              </button>
                            ) : (
                              <span style={{ color: "var(--muted)", fontSize: "12px" }}>—</span>
                            )}
                          </td>
                        </tr>
                      )}
                    />
                    <HistoryPager history={guestHistory} noun="stays" />
                  </>
                )
              )}
            </div>
          </aside>
        )}
      </div>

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
