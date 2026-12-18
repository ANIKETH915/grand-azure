import { RefreshCw, ChevronLeft, ChevronRight, AlertCircle, CheckCircle2, Inbox, X } from "lucide-react";
import { label } from "../../services/apiClient.js";
import { useSession } from "../../context/SessionContext.jsx";
import { roomStates } from "./workspaceConstants.js";

export function SampleBadge({ kind, id }) {
  const { isSample, sampleLabel } = useSession();
  if (!isSample(kind, id)) return null;
  return (
    <span className="pms-sample-tag" data-sample-record={kind}>
      {sampleLabel}
    </span>
  );
}

export function Head({ title, actions, children }) {
  return (
    <header className="pms-head">
      <div className="pms-head-text">
        <h1>{title}</h1>
        {children && <p>{children}</p>}
      </div>
      {actions && <div className="pms-head-actions">{actions}</div>}
    </header>
  );
}

export function Field({ title, children }) {
  return (
    <label className="gx-field">
      <span>{title}</span>
      {children}
    </label>
  );
}

export function Status({ value }) {
  const key = String(value || "").toUpperCase();
  const tone = [
    "AVAILABLE",
    "CONFIRMED",
    "CHECKED_OUT",
    "PAID",
    "COMPLETED",
    "ACTIVE",
    "FINALIZED",
    "CLOSED",
  ].includes(key)
    ? "good"
    : ["CANCELLED", "MAINTENANCE", "URGENT", "INACTIVE", "VOID"].includes(key)
      ? "bad"
      : "pending";
  return (
    <span className={"pms-pill " + tone}>
      <i className="pms-pill-dot" aria-hidden="true" />
      {label(value)}
    </span>
  );
}

export function PageState({ page }) {
  if (page.error) {
    return (
      <div className="pms-banner error" role="alert">
        <AlertCircle size={16} aria-hidden="true" />
        <span>{page.error}</span>
        <button type="button" className="gx-link" onClick={page.reload}>
          Retry
        </button>
      </div>
    );
  }
  if (page.rows === null) {
    return (
      <p className="pms-loading" role="status">
        Loading hotel records…
      </p>
    );
  }
  if (page.rows.length === 0) {
    return (
      <div className="pms-empty">
        <Inbox size={20} aria-hidden="true" />
        <span>No records found on this page.</span>
      </div>
    );
  }
  return null;
}

export function Pager({ page }) {
  return (
    <div className="gx-pagination pms-pager">
      <div className="pms-pager-info">
        {page.rows?.length
          ? `Showing ${page.offset + 1}–${page.offset + page.rows.length}`
          : page.rows
            ? "No records on this page"
            : "Loading records…"}
      </div>
      <div className="pms-pager-controls">
        <button
          type="button"
          className="gx-btn gx-outline"
          disabled={!page.offset}
          onClick={() => page.setOffset((v) => Math.max(0, v - 50))}
        >
          <ChevronLeft size={14} aria-hidden="true" /> Previous
        </button>
        <button
          type="button"
          className="gx-btn gx-outline"
          disabled={!page.rows || page.rows.length < 50 || page.offset >= 10000000}
          onClick={() => page.setOffset((v) => v + 50)}
        >
          Next <ChevronRight size={14} aria-hidden="true" />
        </button>
        <button type="button" className="gx-btn gx-outline" onClick={page.reload}>
          <RefreshCw size={14} aria-hidden="true" /> Refresh
        </button>
      </div>
    </div>
  );
}

export function HistoryPager({ history, noun = "records" }) {
  const rows = history.rows || [];
  const total = history.total;
  const pageSize = history.pageSize || 20;
  const currentPage = Math.floor(history.offset / pageSize) + 1;
  const totalPages = total != null ? Math.max(1, Math.ceil(total / pageSize)) : null;
  const hasNext = total != null ? history.offset + rows.length < total : rows.length >= pageSize;

  return (
    <div className="gx-pagination pms-pager">
      <div className="pms-pager-info">
        {rows.length
          ? `Showing ${history.offset + 1}–${history.offset + rows.length}${total != null ? ` of ${total} ${noun}` : ""}${totalPages ? ` · Page ${currentPage} of ${totalPages}` : ""}`
          : history.loading
            ? `Loading ${noun}…`
            : `No matching ${noun}`}
      </div>
      <div className="pms-pager-controls">
        <button
          type="button"
          className="gx-btn gx-outline"
          disabled={!history.offset || history.loading}
          onClick={() => history.setOffset((v) => Math.max(0, v - pageSize))}
        >
          <ChevronLeft size={14} aria-hidden="true" /> Previous
        </button>
        <button
          type="button"
          className="gx-btn gx-outline"
          disabled={!hasNext || history.loading}
          onClick={() => history.setOffset((v) => v + pageSize)}
        >
          Next <ChevronRight size={14} aria-hidden="true" />
        </button>
        <button type="button" className="gx-btn gx-outline" disabled={history.loading} onClick={history.reload}>
          <RefreshCw size={14} aria-hidden="true" /> Refresh
        </button>
      </div>
    </div>
  );
}

export function ConfirmDialog({ dialog, busy = false, onConfirm, onCancel }) {
  if (!dialog) return null;
  return (
    <div
      className="pms-modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label={dialog.title}
      onClick={(e) => {
        if (!busy && e.target === e.currentTarget) onCancel();
      }}
    >
      <div className="pms-modal">
        <div className="pms-section-head" style={{ marginBottom: 0 }}>
          <h2>{dialog.title}</h2>
          <button
            type="button"
            className="icon-button"
            aria-label="Close confirmation"
            disabled={busy}
            onClick={onCancel}
          >
            <X size={16} />
          </button>
        </div>
        <p className="pms-note" style={{ margin: 0 }}>
          {dialog.message}
        </p>
        <div className="ga-actions">
          <button type="button" className="gx-btn gx-gold" disabled={busy} onClick={onConfirm}>
            {busy ? "Processing…" : dialog.confirmLabel || "Confirm"}
          </button>
          <button type="button" className="gx-btn gx-outline" disabled={busy} onClick={onCancel}>
            Keep / Go back
          </button>
        </div>
      </div>
    </div>
  );
}

export function Table({ headers, rows, render, emptyText = "No matching records." }) {
  if (!rows.length) {
    return (
      <div className="pms-empty">
        <Inbox size={20} aria-hidden="true" />
        <span>{emptyText}</span>
      </div>
    );
  }
  return (
    <div className="gx-table-scroll" tabIndex={0} aria-label="Scrollable records">
      <table className="gx-table">
        <thead>
          <tr>
            {headers.map((h) => (
              <th scope="col" key={h}>
                {h}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>{rows.map(render)}</tbody>
      </table>
    </div>
  );
}

export function Feedback({ m }) {
  return (
    <>
      {m.error && (
        <div className="pms-banner error" role="alert">
          <AlertCircle size={16} aria-hidden="true" />
          <span>{m.error}</span>
        </div>
      )}
      {m.message && (
        <div className="pms-banner success" role="status">
          <CheckCircle2 size={16} aria-hidden="true" />
          <span>{m.message}</span>
        </div>
      )}
    </>
  );
}

export function SnapshotNote({ data }) {
  if (data.error) {
    return (
      <div className="pms-banner error" role="alert">
        <AlertCircle size={16} aria-hidden="true" />
        <span>{data.error}</span>
        <button type="button" className="gx-link" onClick={data.reload}>
          Retry
        </button>
      </div>
    );
  }
  if (data.rows === null) {
    return (
      <p className="pms-loading" role="status">
        Loading hotel records…
      </p>
    );
  }
  if (data.partial) {
    return (
      <p className="pms-note" role="status">
        Showing the first 2,000 records only. Use paginated management screens for older records.
      </p>
    );
  }
  return null;
}

export function Metric({ name, value, detail, tone = "", icon: Icon }) {
  return (
    <div className={"pms-metric " + tone}>
      <div className="pms-metric-top">
        <span>{name}</span>
        {Icon && <Icon size={15} className="pms-metric-icon" aria-hidden="true" />}
      </div>
      <strong>{value ?? "—"}</strong>
      {detail && <small>{detail}</small>}
    </div>
  );
}

export function RoomMetrics({ rows, partial = false }) {
  const count = (state) => (rows ? rows.filter((r) => r.status === state).length : null);
  const prefix = partial ? "≥" : "";
  const show = (n) => (n === null ? "—" : prefix + n);
  return (
    <div className="pms-metrics">
      <Metric name="Total rooms" value={show(rows?.length ?? null)} />
      {roomStates.map((t) => (
        <Metric key={t} name={label(t)} value={show(count(t))} tone={t.toLowerCase()} />
      ))}
      <Metric
        name="Occupancy"
        value={
          rows && !partial && rows.length
            ? Math.round((count("OCCUPIED") / rows.length) * 100) + "%"
            : "—"
        }
        detail="Occupied / total"
      />
    </div>
  );
}
