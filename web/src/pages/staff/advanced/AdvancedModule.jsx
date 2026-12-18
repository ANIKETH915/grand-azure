import { useEffect, useRef, useState } from "react";
import { RefreshCw, Download, Save, ArrowRight, AlertCircle, CheckCircle2, Inbox } from "lucide-react";
import { money, newUuid } from "../../../services/apiClient.js";
import { labels, defaults, initial, format } from "./advancedFormat.js";
import { Field } from "../../../components/staff/AdvancedField.jsx";
import { Table } from "../../../components/staff/AdvancedTable.jsx";
import { csv, saveBlob } from "../../../utils/reportExport.js";
import { Summary } from "../../../components/staff/SummaryAnalytics.jsx";
import { Calendar } from "../../../components/staff/StayCalendarGrid.jsx";
import { Status } from "../../../components/staff/WorkspaceUI.jsx";

function SettingsForm({ rows, actionDef, busy, onSave }) {
  const settingsMap = Object.fromEntries(
    rows.filter((r) => r.setting_key).map((r) => [r.setting_key, r.setting_value ?? ""])
  );
  const [formState, setFormState] = useState(() =>
    Object.fromEntries(
      actionDef.fields.map((f) => [
        f.key,
        String(f.row && settingsMap[f.row] != null ? settingsMap[f.row] : defaults(f.default)),
      ])
    )
  );

  useEffect(() => {
    if (!rows.length) return;
    const map = Object.fromEntries(
      rows.filter((r) => r.setting_key).map((r) => [r.setting_key, r.setting_value ?? ""])
    );
    setFormState(
      Object.fromEntries(
        actionDef.fields.map((f) => [
          f.key,
          String(f.row && map[f.row] != null ? map[f.row] : defaults(f.default)),
        ])
      )
    );
  }, [rows, actionDef]);

  const byKey = Object.fromEntries(actionDef.fields.map((f) => [f.key, f]));
  const groups = [
    { title: "Property Identity", keys: ["hotelName", "hotelAddress"] },
    { title: "Tax & Billing Configuration", keys: ["taxId", "roomTaxPct"] },
    { title: "Standard Operational Hours", keys: ["checkInTime", "checkOutTime"] },
  ];

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        onSave(actionDef, formState);
      }}
    >
      <div className="ga-settings-grid">
        {groups.map((g) => (
          <div className="ga-settings-card" key={g.title}>
            <h3>{g.title}</h3>
            {g.keys
              .map((k) => byKey[k])
              .filter(Boolean)
              .map((f) => (
                <Field
                  key={f.key}
                  field={f}
                  value={formState[f.key] ?? ""}
                  onChange={(val) => setFormState((prev) => ({ ...prev, [f.key]: val }))}
                />
              ))}
          </div>
        ))}
      </div>
      <div className="ga-actions" style={{ marginTop: "16px" }}>
        <button className="gx-btn gx-gold" disabled={busy}>
          <Save size={15} aria-hidden="true" />
          {busy ? "Saving…" : actionDef.label}
        </button>
      </div>
    </form>
  );
}

function ActivityFeed({ rows }) {
  const [search, setSearch] = useState("");
  const [actionFilter, setActionFilter] = useState("");
  const actions = [...new Set(rows.map((r) => r.action || r.event || r.kind).filter(Boolean))];
  const filtered = rows.filter((r) => {
    const act = String(r.action || r.event || r.kind || "");
    if (actionFilter && act !== actionFilter) return false;
    if (!search.trim()) return true;
    return JSON.stringify(r).toLowerCase().includes(search.toLowerCase());
  });

  return (
    <div style={{ display: "grid", gap: "14px" }}>
      <div className="ga-filters">
        <label className="ga-advanced-field">
          <span>Search activity</span>
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Filter by action, staff, or details"
          />
        </label>
        {actions.length > 0 && (
          <label className="ga-advanced-field">
            <span>Activity type</span>
            <select value={actionFilter} onChange={(e) => setActionFilter(e.target.value)}>
              <option value="">All activity types</option>
              {actions.map((a) => (
                <option key={a} value={a}>
                  {labels(a)}
                </option>
              ))}
            </select>
          </label>
        )}
      </div>

      {filtered.length === 0 ? (
        <div className="pms-empty">
          <Inbox size={20} aria-hidden="true" />
          <span>No matching activity records on this page.</span>
        </div>
      ) : (
        <div className="pms-timeline">
          {filtered.map((r, i) => {
            const title = labels(String(r.action || r.event || r.entity || `Record #${i + 1}`));
            const time = r.occurred_at || r.created_at || r.timestamp || r.day || "";
            const metaEntries = Object.entries(r).filter(
              ([k, val]) =>
                val != null &&
                val !== "" &&
                !["action", "event", "occurred_at", "created_at", "timestamp", "snapshot"].includes(k)
            );
            return (
              <div className="pms-timeline-item" key={i}>
                <span className="pms-timeline-dot" aria-hidden="true" />
                <div className="pms-timeline-head">
                  <span className="pms-timeline-title">{title}</span>
                  {time && <span className="pms-timeline-time">{format("occurred_at", time)}</span>}
                </div>
                <div className="pms-timeline-meta">
                  {metaEntries.map(([k, val]) => (
                    <span key={k}>
                      <strong>{labels(k)}:</strong> {format(k, val)}
                    </span>
                  ))}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}

export function Module({ view: v, booking, setBooking, openTab, admin, call }) {
  const start = () => ({
    ...initial(v.fields),
    ...(v.fields.some((x) => x.key === "bookingId") ? { bookingId: booking } : {}),
  });

  const [draft, setDraft] = useState(start);
  const [filters, setFilters] = useState(start);
  const [offset, setOffset] = useState(0);
  const [rows, setRows] = useState([]);
  const [selected, setSelected] = useState(-1);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(true);
  const [action, setAction] = useState(null);
  const [values, setValues] = useState({});
  const [options, setOptions] = useState({});

  const lock = useRef(false);
  const generation = useRef(0);
  const alive = useRef(true);
  const selectedRow = rows[selected];
  const key = JSON.stringify(filters);
  const hasBooking = v.fields.some((f) => f.key === "bookingId");
  const valid = !hasBooking || /^\d+$/.test(filters.bookingId);

  useEffect(() => {
    alive.current = true;
    return () => {
      alive.current = false;
      generation.current++;
    };
  }, []);

  async function load(quiet = false) {
    if (lock.current || !valid) {
      setLoading(false);
      return;
    }
    const n = ++generation.current;
    try {
      if (!quiet) setLoading(true);
      const q = new URLSearchParams({
        ...filters,
        ...v.fixed,
        limit: "50",
        offset: String(offset),
      });
      const result = await call("/operations/" + v.key + "?" + q);
      if (alive.current && n === generation.current) {
        setRows(result);
        setSelected(-1);
        setError("");
      }
    } catch (e) {
      if (alive.current && n === generation.current) setError(e.message);
    } finally {
      if (alive.current && n === generation.current) setLoading(false);
    }
  }

  useEffect(() => {
    setRows([]);
    setSelected(-1);
    load();
    return () => {
      generation.current++;
    };
  }, [key, offset, call]);

  useEffect(() => {
    const timer = setInterval(() => {
      if (!document.hidden && !lock.current && !action && selected < 0 && v.key !== "settings") {
        load(true);
      }
    }, 12000);
    return () => clearInterval(timer);
  }, [key, offset, call, action, selected < 0, v.key]);

  useEffect(() => {
    const wanted = [...v.fields, ...(action?.fields || [])].map((f) => f.kind);
    let live = true;
    const paths = {
      booking: "/operations/folios?limit=100",
      room: "/rooms?limit=100",
      guest: "/guests?limit=100",
      service: "/operations/catalog?limit=100",
    };
    for (const kind of Object.keys(paths)) {
      if (wanted.includes(kind)) {
        call(paths[kind])
          .then((rs) => {
            if (!live) return;
            setOptions((o) => ({
              ...o,
              [kind]: rs
                .filter((r) => kind !== "service" || r.active)
                .map((r) => ({
                  value: String(r.booking_id ?? r.roomId ?? r.customerId ?? r.id),
                  label:
                    kind === "booking"
                      ? `#${r.booking_id} · ${r.guest} · Room ${r.room_number}`
                      : kind === "room"
                        ? `${r.roomNumber} · #${r.roomId}`
                        : kind === "guest"
                          ? `${r.fullName} · #${r.customerId}`
                          : `${r.name} · ${money(Number(r.price))}`,
                })),
            }));
          })
          .catch((e) => {
            if (live) setError(e.message);
          });
      }
    }
    return () => {
      live = false;
    };
  }, [call, action, v]);

  function apply(e) {
    e?.preventDefault();
    if (hasBooking) setBooking(draft.bookingId);
    setOffset(0);
    setSelected(-1);
    setFilters({ ...draft });
    setNotice("");
    if (JSON.stringify(draft) === key && offset === 0) load();
  }

  function begin(a) {
    if (a.selected && !selectedRow) return;
    if (a.key === "export-csv") {
      saveBlob(
        new Blob(["\uFEFF", csv(rows)], { type: "text/csv;charset=utf-8" }),
        "GrandAzure-" + v.key + ".csv"
      );
      setNotice("Loaded report exported.");
      return;
    }
    if (a.key === "view-bill" || a.key === "view-payments") {
      setBooking(String(selectedRow.booking_id));
      openTab(a.key === "view-bill" ? "bill" : "payments");
      return;
    }
    if (a.key === "pdf") {
      execute(a, {});
      return;
    }
    const settings = Object.fromEntries(
      rows.filter((r) => r.setting_key).map((r) => [r.setting_key, r.setting_value])
    );
    const r = v.key === "settings" ? settings : selectedRow || {};
    setValues(
      Object.fromEntries(
        a.fields.map((f) => [
          f.key,
          String(f.row && r[f.row] != null ? r[f.row] : defaults(f.default)),
        ])
      )
    );
    generation.current++;
    setLoading(false);
    setAction({ ...a, record: selectedRow });
  }

  async function execute(a, input) {
    if (lock.current) return;
    if (a.confirm && !window.confirm(a.label + "? Confirm actual hotel transaction or change.")) {
      return;
    }
    lock.current = true;
    generation.current++;
    setBusy(true);
    setError("");
    setNotice("");
    const row = a.record || selectedRow;
    try {
      if (a.key === "pdf") {
        const data = await call("/operations/invoice/" + encodeURIComponent(filters.bookingId));
        const bytes = Uint8Array.from(atob(data.pdf), (c) => c.charCodeAt(0));
        saveBlob(new Blob([bytes], { type: "application/pdf" }), data.filename);
        setNotice("Invoice downloaded. Open the PDF to print.");
      } else if (a.key === "allocate") {
        await call("/bookings", {
          method: "POST",
          body: {
            roomId: Number(row.room_id),
            customerId: Number(input.customerId),
            checkIn: filters.from,
            checkOut: filters.to,
            guestCount: Number(filters.guests),
          },
        });
        setNotice("Reservation saved. Open Reservations to manage it.");
      } else {
        await call("/operations/" + a.key, {
          method: "POST",
          body: {
            ...v.fixed,
            ...(hasBooking ? { bookingId: filters.bookingId } : {}),
            ...input,
            requestId: newUuid(),
          },
        });
        setNotice("Saved on server.");
      }
      setAction(null);
      setSelected(-1);
    } catch (e) {
      setError(e.message + " Review the current records before retrying.");
    } finally {
      lock.current = false;
      setBusy(false);
      if (alive.current) load();
    }
  }

  const summary = v.mode === "bill" ? rows[0] : null;
  const visibleActions = v.actions.filter((a) => !a.admin || admin);
  const settingsAction = v.key === "settings" ? visibleActions[0] : null;
  const exportAction = visibleActions.find((a) => a.key === "export-csv");
  const isTaskView = v.key === "tasks";

  return (
    <>
      <section className="pms-panel ga-advanced-panel">
        <div className="pms-section-head">
          <div>
            <h2>{v.label}</h2>
            <p>{v.description}</p>
          </div>
          <div className="ga-actions">
            {exportAction && (
              <button
                type="button"
                className="gx-btn gx-outline"
                disabled={busy || loading || !rows.length}
                onClick={() => begin(exportAction)}
              >
                <Download size={14} aria-hidden="true" /> Export CSV
              </button>
            )}
            <button
              type="button"
              className="gx-btn gx-outline"
              disabled={busy || !!action}
              onClick={() => load()}
            >
              <RefreshCw size={14} aria-hidden="true" /> Refresh
            </button>
          </div>
        </div>

        {v.fields.length > 0 && (
          <form className="ga-filters" onSubmit={apply}>
            {v.fields.map((f) => (
              <Field
                key={f.key}
                field={f}
                value={draft[f.key] ?? ""}
                choices={options[f.kind]}
                onChange={(x) => setDraft((o) => ({ ...o, [f.key]: x }))}
              />
            ))}
            <button className="gx-btn gx-gold" disabled={busy || !!action}>
              Apply
            </button>
          </form>
        )}

        {v.fields.some((f) => ["booking", "room", "guest", "service"].includes(f.kind)) && (
          <p className="ga-hint">
            Choosers display up to 100 records; select older reservations from the Guest Folios list.
          </p>
        )}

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

        {loading ? (
          <p className="pms-loading" role="status">
            Loading current records…
          </p>
        ) : !valid ? (
          <div className="pms-empty">
            <Inbox size={20} aria-hidden="true" />
            <span>Select a reservation above to view its billing records.</span>
          </div>
        ) : v.key === "settings" && settingsAction ? (
          <SettingsForm rows={rows} actionDef={settingsAction} busy={busy} onSave={execute} />
        ) : v.key === "audit" ? (
          <ActivityFeed rows={rows} />
        ) : v.mode === "floor" ? (
          rows.length ? (
            <div className="ga-floor">
              {rows.map((r, i) => (
                <button
                  type="button"
                  key={r.room_id}
                  className={
                    "ga-room " + r.status.toLowerCase() + (selected === i ? " ga-selected" : "")
                  }
                  onClick={() => setSelected(i)}
                >
                  <div className="pms-room-card-top">
                    <strong>{r.room_number}</strong>
                    <Status value={r.status} />
                  </div>
                  <span>{labels(r.room_type)}</span>
                  <small>{money(Number(r.price))} / night</small>
                </button>
              ))}
            </div>
          ) : (
            <div className="pms-empty">
              <Inbox size={20} aria-hidden="true" />
              <span>No rooms found on this floor.</span>
            </div>
          )
        ) : v.mode === "calendar" ? (
          <>
            <Calendar rows={rows} filters={filters} selected={selected} choose={setSelected} />
            {selectedRow && (
              <div className="pms-banner success">
                <span>
                  <strong>{selectedRow.guest}</strong> · Room {selectedRow.room_number} ·{" "}
                  {format("check_in", selectedRow.check_in)} –{" "}
                  {format("check_out", selectedRow.check_out)} · {labels(selectedRow.booking_status)}
                </span>
              </div>
            )}
          </>
        ) : v.mode === "summary" ? (
          <>
            <Summary rows={rows} kind={v.key === "closing" ? "closing" : "analytics"} />
            {rows.slice(1).length > 0 && (
              <div style={{ display: "grid", gap: "8px" }}>
                <h3>{v.key === "closing" ? "Closing History" : "Daily Financial Breakdown"}</h3>
                <Table rows={rows.slice(1)} selected={-1} choose={() => {}} selectable={false} />
              </div>
            )}
          </>
        ) : v.mode === "bill" && summary ? (
          <>
            <div className="ga-metrics">
              {Object.entries(summary)
                .filter(([k]) => k !== "snapshot")
                .map(([k, x]) => (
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
                    <strong>{format(k, x)}</strong>
                  </div>
                ))}
            </div>
            {summary.snapshot ? (
              <pre className="ga-invoice">{summary.snapshot}</pre>
            ) : (
              <div style={{ display: "grid", gap: "8px" }}>
                <h3>Charge Breakdown</h3>
                <Table
                  rows={rows.slice(1)}
                  columns={["description", "gross", "discount", "tax_pct", "tax", "total"]}
                  selected={-1}
                  choose={() => {}}
                  selectable={false}
                />
              </div>
            )}
          </>
        ) : v.key === "allocation" ? (
          rows.length ? (
            <div className="ga-smart-grid">
              {rows.map((r, i) => (
                <button
                  type="button"
                  key={r.room_id}
                  className={"ga-smart-card" + (selected === i ? " ga-selected" : "")}
                  onClick={() => setSelected(i)}
                >
                  <div className="ga-smart-top">
                    <strong>
                      #{i + 1} · Room {r.room_number}
                    </strong>
                    <Status value={r.status} />
                  </div>
                  <div className="pms-room-meta">
                    <span>{labels(r.room_type)}</span>
                    <span>Floor {r.floor}</span>
                    <span>Up to {r.capacity} guests</span>
                  </div>
                  <div className="ga-price-compare">
                    <div>
                      <small>Nightly rate</small>
                      <strong>{money(Number(r.price))}</strong>
                    </div>
                    <ArrowRight size={14} aria-hidden="true" />
                    <div>
                      <small>Stay total</small>
                      <strong>{money(Number(r.stay_total))}</strong>
                    </div>
                  </div>
                  <small style={{ color: "var(--muted)" }}>Match score: {r.score}</small>
                </button>
              ))}
            </div>
          ) : (
            <div className="pms-empty">
              <Inbox size={20} aria-hidden="true" />
              <span>No matching rooms found for these criteria.</span>
            </div>
          )
        ) : v.key === "pricing" ? (
          rows.length ? (
            <div className="ga-smart-grid">
              {rows.map((r, i) => {
                const adj = Number(r.adjustment_pct) || 0;
                return (
                  <button
                    type="button"
                    key={r.room_id}
                    className={"ga-smart-card" + (selected === i ? " ga-selected" : "")}
                    onClick={() => setSelected(i)}
                  >
                    <div className="ga-smart-top">
                      <strong>Room {r.room_number}</strong>
                      <span className={"pms-pill " + (adj > 0 ? "good" : adj < 0 ? "pending" : "pending")}>
                        {adj > 0 ? `+${adj}%` : `${adj}%`}
                      </span>
                    </div>
                    <div className="pms-room-meta">
                      <span>{labels(r.room_type)}</span>
                      <span>
                        Booked {r.booked}/{r.inventory} ({r.occupancy_pct}%)
                      </span>
                    </div>
                    <div className="ga-price-compare">
                      <div>
                        <small>Current base</small>
                        <strong>{money(Number(r.price))}</strong>
                      </div>
                      <ArrowRight size={14} aria-hidden="true" />
                      <div>
                        <small>Recommended</small>
                        <strong>{money(Number(r.recommended))}</strong>
                      </div>
                    </div>
                  </button>
                );
              })}
            </div>
          ) : (
            <div className="pms-empty">
              <Inbox size={20} aria-hidden="true" />
              <span>No price recommendations available for this date.</span>
            </div>
          )
        ) : (
          <>
            {isTaskView && rows.length > 0 && (
              <div className="pms-metrics" style={{ marginBottom: 0 }}>
                <div className="pms-metric">
                  <span>Tasks on page</span>
                  <strong>{rows.length}</strong>
                </div>
                <div className="pms-metric cleaning">
                  <span>Pending / In progress</span>
                  <strong>
                    {rows.filter((r) => ["PENDING", "IN_PROGRESS", "OPEN"].includes(String(r.status).toUpperCase())).length}
                  </strong>
                </div>
                <div className="pms-metric available">
                  <span>Completed</span>
                  <strong>
                    {rows.filter((r) => String(r.status).toUpperCase() === "COMPLETED").length}
                  </strong>
                </div>
              </div>
            )}
            <Table rows={rows} columns={v.columns} selected={selected} choose={setSelected} />
          </>
        )}

        {v.paged && (
          <div className="gx-pagination pms-pager">
            <span className="pms-pager-info">Page {offset / 50 + 1}</span>
            <div className="pms-pager-controls">
              <button
                type="button"
                className="gx-btn gx-outline"
                disabled={busy || !!action || !offset}
                onClick={() => setOffset((n) => n - 50)}
              >
                Previous
              </button>
              <button
                type="button"
                className="gx-btn gx-outline"
                disabled={busy || !!action || rows.length < 50 || offset >= 100000}
                onClick={() => setOffset((n) => n + 50)}
              >
                Next
              </button>
            </div>
          </div>
        )}

        {v.key !== "settings" && visibleActions.filter((a) => a.key !== "export-csv").length > 0 && (
          <div className="ga-actions">
            {visibleActions
              .filter((a) => a.key !== "export-csv")
              .map((a, i) => (
                <button
                  key={i}
                  type="button"
                  className={"gx-btn " + (i === 0 ? "gx-gold" : "gx-outline")}
                  disabled={busy || loading || !valid || !!action || (a.selected && !selectedRow)}
                  onClick={() => begin(a)}
                >
                  {a.label}
                </button>
              ))}
          </div>
        )}
      </section>

      {action && (
        <section className="pms-panel ga-action-form">
          <h2>{action.label}</h2>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              execute(action, values);
            }}
          >
            <div className="ga-filters">
              {action.fields.map((f) => (
                <Field
                  key={f.key}
                  field={f}
                  value={values[f.key] ?? ""}
                  choices={options[f.kind]}
                  onChange={(x) => setValues((o) => ({ ...o, [f.key]: x }))}
                />
              ))}
            </div>
            <div className="ga-actions">
              <button className="gx-btn gx-gold" disabled={busy}>
                Confirm {action.label.toLowerCase()}
              </button>
              <button
                type="button"
                className="gx-btn gx-outline"
                disabled={busy}
                onClick={() => setAction(null)}
              >
                Cancel
              </button>
            </div>
          </form>
        </section>
      )}
    </>
  );
}
