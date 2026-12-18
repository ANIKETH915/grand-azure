import { useState } from "react";
import { Inbox } from "lucide-react";
import { formatTime } from "../../utils/auditTime.js";
import { useRecords } from "../../hooks/useStaffRecords.js";
import { Pager, Result } from "../../components/staff/AccountUI.jsx";
import { Head } from "../../components/staff/WorkspaceUI.jsx";

function formatAction(action) {
  return String(action || "")
    .replaceAll("_", " ")
    .toLowerCase()
    .replace(/^./, (c) => c.toUpperCase());
}

export function StaffAudit() {
  const data = useRecords("/audit");
  const [query, setQuery] = useState("");
  const [actionFilter, setActionFilter] = useState("");

  const all = data.rows || [];
  const actions = [...new Set(all.map((a) => a.action).filter(Boolean))];
  const filtered = all.filter((a) => {
    if (actionFilter && a.action !== actionFilter) return false;
    if (!query.trim()) return true;
    const text = `#${a.auditId} #${a.actorId} ${a.action} ${a.targetKind} #${a.targetId}`.toLowerCase();
    return text.includes(query.toLowerCase());
  });

  return (
    <>
      <Head title="Audit History">
        Chronological record of employee account changes, password updates, and guest profile edits.
      </Head>

      <div className="pms-toolbar">
        <label className="gx-field">
          <span>Search audit events</span>
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Action, record type, or reference"
          />
        </label>
        {actions.length > 0 && (
          <label className="gx-field">
            <span>Filter by action</span>
            <select value={actionFilter} onChange={(e) => setActionFilter(e.target.value)}>
              <option value="">All actions</option>
              {actions.map((act) => (
                <option key={act} value={act}>
                  {formatAction(act)}
                </option>
              ))}
            </select>
          </label>
        )}
      </div>

      <Result data={data} />

      {data.rows && (
        <section className="pms-panel">
          {filtered.length === 0 ? (
            <div className="pms-empty">
              <Inbox size={20} aria-hidden="true" />
              <span>No audit events match your filter on this page.</span>
            </div>
          ) : (
            <div className="pms-timeline" aria-label="Audit timeline">
              {filtered.map((a) => (
                <article className="pms-timeline-item" key={a.auditId}>
                  <span className="pms-timeline-dot" aria-hidden="true" />
                  <div className="pms-timeline-head">
                    <span className="pms-timeline-title">{formatAction(a.action)}</span>
                    <span className="pms-timeline-time">{formatTime(a.occurredAt)}</span>
                  </div>
                  <div className="pms-timeline-meta">
                    <span>Entry #{a.auditId}</span>
                    <span>Performed by Staff #{a.actorId}</span>
                    <span>
                      Record: {formatAction(a.targetKind)} #{a.targetId}
                    </span>
                  </div>
                </article>
              ))}
            </div>
          )}
          <Pager data={data} />
        </section>
      )}
    </>
  );
}
