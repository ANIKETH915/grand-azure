import { ChevronLeft, ChevronRight, RefreshCw, AlertCircle, CheckCircle2, Inbox } from "lucide-react";

export const field = (title, name, props = {}) => (
  <label className="gx-field">
    <span>{title}</span>
    <input name={name} {...props} />
  </label>
);

export function Pager({ data }) {
  return (
    <div className="gx-pagination pms-pager">
      <div className="pms-pager-info">
        {data.rows?.length
          ? `Showing ${data.offset + 1}–${data.offset + data.rows.length}`
          : "No records"}
      </div>
      <div className="pms-pager-controls">
        <button
          type="button"
          className="gx-btn gx-outline"
          disabled={!data.offset}
          onClick={() => data.setOffset((v) => Math.max(0, v - 50))}
        >
          <ChevronLeft size={14} aria-hidden="true" /> Previous
        </button>
        <button
          type="button"
          className="gx-btn gx-outline"
          disabled={!data.rows || data.rows.length < 50 || data.offset >= 100000}
          onClick={() => data.setOffset((v) => v + 50)}
        >
          Next <ChevronRight size={14} aria-hidden="true" />
        </button>
        <button type="button" className="gx-btn gx-outline" onClick={data.reload}>
          <RefreshCw size={14} aria-hidden="true" /> Refresh
        </button>
      </div>
    </div>
  );
}

export function Result({ data }) {
  if (data.error) {
    return (
      <div className="pms-banner error" role="alert">
        <AlertCircle size={16} aria-hidden="true" />
        <span>{data.error}</span>
      </div>
    );
  }
  if (data.rows === null) {
    return (
      <p className="pms-loading" role="status">
        Loading records…
      </p>
    );
  }
  if (!data.rows.length) {
    return (
      <div className="pms-empty">
        <Inbox size={20} aria-hidden="true" />
        <span>No records on this page.</span>
      </div>
    );
  }
  return null;
}

export function Feedback({ state }) {
  return (
    <>
      {state.error && (
        <div className="pms-banner error" role="alert">
          <AlertCircle size={16} aria-hidden="true" />
          <span>{state.error}</span>
        </div>
      )}
      {state.message && (
        <div className="pms-banner success" role="status">
          <CheckCircle2 size={16} aria-hidden="true" />
          <span>{state.message}</span>
        </div>
      )}
    </>
  );
}
