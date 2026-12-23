import { useState } from "react";
import { Link } from "react-router-dom";
import { BedDouble, ClipboardList, ConciergeBell, Download, History, Package, Receipt, RefreshCw, Search, Settings2, Tags, UserCog } from "lucide-react";
import { label } from "../../services/apiClient.js";
import { useRecords } from "../../hooks/useStaffRecords.js";
import { parseTime } from "../../utils/auditTime.js";
import { formatDate, weekday } from "../../utils/displayDate.js";
import { csv, saveBlob } from "../../utils/reportExport.js";
import { hotelToday } from "../../utils/stay.js";
import { Empty } from "../frontdesk/parts.jsx";
import { Problem, Skeleton } from "../billing/parts.jsx";

const PAGE = 50;
const ISO = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Kolkata", year: "numeric", month: "2-digit", day: "2-digit" });
const CLOCK = new Intl.DateTimeFormat("en-IN", { timeZone: "Asia/Kolkata", hour: "numeric", minute: "2-digit" });

/** What each kind of record is called, and where it can be opened. */
const KINDS = {
  BOOKING: ["Booking", ConciergeBell, (id) => "/staff/front-desk?booking=" + id],
  ROOM: ["Room record", BedDouble],
  TASK: ["Task", ClipboardList],
  INVENTORY: ["Item", Package],
  SERVICE: ["Service", Receipt, () => "/staff/billing?view=services"],
  RULE: ["Season rule", Tags, () => "/staff/prices?view=rules"],
  CLOSING: ["Daily closing", Receipt, () => "/staff/reports?view=closing"],
  SETTINGS: ["Hotel details", Settings2, () => "/staff/settings"],
  STAFF: ["Staff", UserCog, () => "/staff/employees"],
};

const NAMES = {
  FOLIO_OPENED: "Bill started",
  CHECK_IN: "Checked in",
  LATE_CHECK_IN: "Checked in late",
  CHECK_OUT: "Checked out",
  EARLY_CHECK_OUT: "Checked out early",
  EARLY_INVOICE_ISSUED: "Invoice issued for an early departure",
  FINANCIAL_DAY_CLOSED: "Day closed",
  PRICING_RULE_SAVED: "Season rule saved",
  SERVICE_CHARGED: "Service added to the bill",
};
const words = (action) => NAMES[action] || label(action);
const isMoney = (action) => /FOLIO|INVOICE|PAYMENT|REFUND|DISCOUNT|CHARGED/.test(action);

function Target({ entry }) {
  const [name, , to] = KINDS[entry.target_kind] || [label(entry.target_kind)];
  const text = ["CLOSING", "SETTINGS"].includes(entry.target_kind) ? name : `${name} ${entry.target_id}`;
  return to ? (
    <Link className="gx-link" to={to(entry.target_id)}>
      {text}
    </Link>
  ) : (
    <span>{text}</span>
  );
}

/** Who changed what, a day at a time. */
export function ActivityLog() {
  const data = useRecords("/operations/audit");
  const [query, setQuery] = useState("");
  const [action, setAction] = useState("");
  const today = hotelToday();
  const all = data.rows || [];
  const actions = [...new Set(all.map((a) => a.action))].sort();
  const q = query.trim().toLowerCase();
  const rows = all.filter((a) => (!action || a.action === action) && `${words(a.action)} ${a.actor || ""} ${label(a.target_kind)} ${a.target_id} #${a.audit_id}`.toLowerCase().includes(q));
  const days = new Map();
  for (const row of rows) {
    const at = parseTime(row.occurred_at);
    const day = ISO.format(at);
    if (!days.has(day)) days.set(day, []);
    days.get(day).push({ ...row, at });
  }

  return (
    <div className="fd rm ad">
      <div className="fd-bar ad-titlebar">
        <h1>Activity log</h1>
        <div className="fd-bar-end">
          <button
            type="button"
            className="gx-btn gx-outline is-small"
            disabled={!all.length}
            onClick={() => saveBlob(new Blob(["\uFEFF", csv(all)], { type: "text/csv;charset=utf-8" }), "GrandAzure-activity.csv")}
          >
            <Download size={16} aria-hidden="true" /> Download this page
          </button>
          <button type="button" className="gx-link fd-refresh" onClick={data.reload}>
            <RefreshCw size={16} aria-hidden="true" /> Refresh
          </button>
        </div>
      </div>
      <div className="fd-tools">
        <div className="fd-filters">
          <label className="fd-filter is-wide">
            <Search size={17} aria-hidden="true" />
            <input type="search" value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Person, action or number" aria-label="Search this page of activity" />
          </label>
          <label className="fd-filter">
            <span>Action</span>
            <select value={action} onChange={(e) => setAction(e.target.value)}>
              <option value="">Any</option>
              {actions.map((a) => (
                <option key={a} value={a}>
                  {words(a)}
                </option>
              ))}
            </select>
          </label>
        </div>
      </div>
      {data.error && <Problem onRetry={data.reload}>{data.error}</Problem>}
      {!data.rows && !data.error && <Skeleton what="activity" lines={7} />}
      {data.rows && !rows.length && <Empty icon={History} title={all.length ? "Nothing on this page matches." : "Nothing has been recorded yet."} />}
      <div className="ad-log">
        {[...days].map(([day, entries]) => (
          <section key={day} aria-label={formatDate(day)}>
            <h2>
              {day === today ? "Today" : weekday(day, "long")}
              <small>{formatDate(day)}</small>
            </h2>
            <ol>
              {entries.map((a) => {
                const Icon = isMoney(a.action) ? Receipt : KINDS[a.target_kind]?.[1] || History;
                return (
                  <li key={a.audit_id}>
                    <time dateTime={a.at.toISOString()}>{CLOCK.format(a.at)}</time>
                    <span className="ad-log-dot" aria-hidden="true">
                      <Icon size={16} strokeWidth={1.8} />
                    </span>
                    <div>
                      <b>{words(a.action)}</b>
                      <span>
                        <Target entry={a} /> by {a.actor || "a removed account"}
                      </span>
                    </div>
                    <small>#{a.audit_id}</small>
                  </li>
                );
              })}
            </ol>
          </section>
        ))}
      </div>
      {(data.offset > 0 || all.length === PAGE) && (
        <div className="ad-turn">
          <button type="button" className="gx-btn gx-outline is-small" disabled={!data.offset} onClick={() => data.setOffset((n) => n - PAGE)}>
            Newer
          </button>
          <span>Page {data.offset / PAGE + 1}</span>
          <button type="button" className="gx-btn gx-outline is-small" disabled={all.length < PAGE} onClick={() => data.setOffset((n) => n + PAGE)}>
            Older
          </button>
        </div>
      )}
    </div>
  );
}
