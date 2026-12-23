import { Children, cloneElement, isValidElement } from "react";
import { RefreshCw, ChevronLeft, ChevronRight, AlertCircle, CheckCircle2 } from "lucide-react";
import { label } from "../../services/apiClient.js";
import { useSession } from "../../context/SessionContext.jsx";
import { ROOM_STATE_NAMES } from "./workspaceConstants.js";
import { Dialog } from "../ui/Dialog.jsx";

export function SampleBadge({ kind, id }) {
  const { isSample, sampleLabel } = useSession();
  if (!isSample(kind, id)) return null;
  return (
    <span className="pms-sample-tag" data-sample-record={kind} title={sampleLabel}>
      Sample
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
    "CHECKED_OUT",
    "PAID",
    "COMPLETED",
    "ACTIVE",
    "FINALIZED",
    "CLOSED",
    "IN_STOCK",
  ].includes(key)
    ? "good"
    : ["CANCELLED", "MAINTENANCE", "URGENT", "INACTIVE", "VOID", "OUT_OF_STOCK"].includes(key)
      ? "bad"
      : ["CHECKED_IN", "OCCUPIED", "CONFIRMED", "ISSUED"].includes(key)
        ? "info"
        : key === "NORMAL"
          ? "plain"
          : "pending";
  return (
    <span className={"pms-pill " + tone}>
      {ROOM_STATE_NAMES[key] || label(value)}
    </span>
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
          ? `${history.offset + 1}–${history.offset + rows.length}${total != null ? ` of ${total} ${noun}` : ""}${totalPages ? ` · Page ${currentPage} of ${totalPages}` : ""}`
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
    <Dialog title={dialog.title} busy={busy} onClose={onCancel}>
      <p>{dialog.message}</p>
      <div className="ga-actions">
        <button
          type="button"
          data-autofocus
          className={"gx-btn " + (dialog.danger ? "gx-danger" : "gx-gold")}
          disabled={busy}
          onClick={onConfirm}
        >
          {busy ? "Working…" : dialog.confirmLabel || "Confirm"}
        </button>
        <button type="button" className="gx-btn gx-outline" disabled={busy} onClick={onCancel}>
          Go back
        </button>
      </div>
    </Dialog>
  );
}

// Gives each cell its column name, so rows can become readable cards on a phone.
function withLabels(row, headers) {
  if (!isValidElement(row)) return row;
  return cloneElement(
    row,
    undefined,
    Children.toArray(row.props.children).map((cell, i) =>
      isValidElement(cell) ? cloneElement(cell, { "data-label": headers[i] }) : cell
    )
  );
}

export function Table({ headers, rows, render, emptyText = "Nothing matches." }) {
  if (!rows.length) {
    return (
      <div className="pms-empty">
        <span>{emptyText}</span>
      </div>
    );
  }
  return (
    <div className="gx-table-scroll" tabIndex={0} role="region" aria-label="Records">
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
        <tbody>{rows.map((row, i) => withLabels(render(row, i), headers))}</tbody>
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
        Loading…
      </p>
    );
  }
  if (data.partial) {
    return (
      <p className="pms-note" role="status">
        Only the first 2,000 records are shown here.
      </p>
    );
  }
  return null;
}
