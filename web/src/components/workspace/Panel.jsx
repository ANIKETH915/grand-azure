import { AlertCircle, RefreshCw } from "lucide-react";

/** A workspace card: small gold line, title, and an optional link or legend on the right. */
export function Panel({ id, eyebrow, title, aside, className = "", children }) {
  return (
    <section className={("ws-panel " + className).trim()} aria-labelledby={id}>
      <header className="ws-panel-head">
        <div>
          {eyebrow && <p className="ws-eyebrow">{eyebrow}</p>}
          <h2 id={id}>{title}</h2>
        </div>
        {aside}
      </header>
      {children}
    </section>
  );
}

/** Stands in for a snapshot that is still loading, failed or incomplete. Returns nothing once it is whole. */
export function DataState({ data, what, lines = 3 }) {
  if (data.error) {
    return (
      <div className="ws-problem" role="alert">
        <AlertCircle size={18} aria-hidden="true" />
        <span>{data.error}</span>
        <button type="button" className="gx-btn gx-outline" onClick={data.reload}>
          <RefreshCw size={15} aria-hidden="true" /> Try again
        </button>
      </div>
    );
  }
  if (data.rows === null) {
    return (
      <div className="ws-loading" role="status">
        <span className="sr-only">Loading {what}</span>
        {Array.from({ length: lines }, (_, i) => (
          <i key={i} />
        ))}
      </div>
    );
  }
  if (data.partial) return <p className="ws-hint">Only the first 2,000 {what} are counted here, so totals are hidden.</p>;
  return null;
}

export function StatusChip({ tone, icon: Icon, children }) {
  return (
    <span className={"ws-chip is-" + tone}>
      {Icon && <Icon size={13} strokeWidth={2.2} aria-hidden="true" />}
      {children}
    </span>
  );
}
