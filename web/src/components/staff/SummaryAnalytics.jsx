import { BarChart3, CheckCircle2, Clock } from "lucide-react";
import { money } from "../../services/apiClient.js";
import { labels, format } from "../../pages/staff/advanced/advancedFormat.js";

const REVENUE_KEYS = ["invoice_total", "collections", "refunds", "net_collections", "collected", "counted"];

function shortInr(n) {
  if (!Number.isFinite(n)) return "₹0";
  if (Math.abs(n) >= 100000) return `₹${(n / 100000).toFixed(1)}L`;
  if (Math.abs(n) >= 1000) return `₹${(n / 1000).toFixed(1)}k`;
  return `₹${Math.round(n)}`;
}

export function Summary({ rows, kind = "analytics" }) {
  if (!rows.length) {
    return (
      <div className="pms-empty">
        <BarChart3 size={22} aria-hidden="true" />
        <span>No financial activity recorded for the selected period.</span>
      </div>
    );
  }

  const r = rows[0];
  const entries = Object.entries(r).filter(([k]) => k !== "snapshot");

  if (kind === "closing") {
    const isClosed =
      String(r.status || r.closing_status || "").toUpperCase() === "CLOSED" ||
      r.closed === true;
    return (
      <div className="ga-analytics-groups">
        <div className="ga-chart-card">
          <div className="ga-chart-header">
            <div>
              <h3>Daily Reconciliation Summary</h3>
              <p className="pms-note" style={{ margin: "2px 0 0" }}>
                Review recorded collections, refunds, and net balance before closing the operational date.
              </p>
            </div>
            <span className={"pms-pill " + (isClosed ? "good" : "pending")}>
              {isClosed ? <CheckCircle2 size={13} aria-hidden="true" /> : <Clock size={13} aria-hidden="true" />}
              {isClosed ? "Closed" : "Open for closing"}
            </span>
          </div>
          <div className="ga-metrics">
            {entries.map(([k, x]) => (
              <div
                key={k}
                className={
                  ["net_collections", "collections", "collected"].includes(k)
                    ? "ga-metric-accent"
                    : ["open_folio_balance", "refunds", "due"].includes(k)
                      ? "ga-metric-due"
                      : ""
                }
              >
                <span>{labels(k)}</span>
                <strong>{format(k, x)}</strong>
              </div>
            ))}
          </div>
        </div>
      </div>
    );
  }

  const revenueEntries = entries.filter(([k]) => REVENUE_KEYS.includes(k));
  const opsEntries = entries.filter(([k]) => !REVENUE_KEYS.includes(k) && !["from", "to"].includes(k));
  const daily = rows.filter((x) => x.day).slice(-31);
  const maxVal = Math.max(
    1,
    ...daily.flatMap((x) => [Number(x.invoice_total) || 0, Number(x.collections) || 0])
  );
  const hasTrendData = daily.some(
    (x) => (Number(x.invoice_total) || 0) > 0 || (Number(x.collections) || 0) > 0
  );

  const collectedNum = Math.max(0, Number(r.collections) || 0);
  const refundsNum = Math.max(0, Number(r.refunds) || 0);
  const openBalanceNum = Math.max(0, Number(r.open_folio_balance) || 0);
  const breakdownTotal = collectedNum + refundsNum + openBalanceNum;

  const chartW = Math.max(520, daily.length * 46 + 72);
  const chartH = 210;
  const padL = 58;
  const padR = 16;
  const padT = 16;
  const padB = 34;
  const plotW = chartW - padL - padR;
  const plotH = chartH - padT - padB;
  const groupW = daily.length ? plotW / daily.length : plotW;
  const barW = Math.max(8, Math.min(18, groupW * 0.34));

  return (
    <div className="ga-analytics-groups">
      {revenueEntries.length > 0 && (
        <div className="ga-kpi-group">
          <div className="ga-kpi-group-title">Revenue &amp; Collections</div>
          <div className="ga-metrics">
            {revenueEntries.map(([k, x]) => (
              <div
                key={k}
                className={
                  ["invoice_total", "net_collections", "collections"].includes(k)
                    ? "ga-metric-accent"
                    : k === "refunds"
                      ? "ga-metric-due"
                      : ""
                }
              >
                <span>{labels(k)}</span>
                <strong>{format(k, x)}</strong>
              </div>
            ))}
          </div>
        </div>
      )}

      {opsEntries.length > 0 && (
        <div className="ga-kpi-group">
          <div className="ga-kpi-group-title">Receivables &amp; Operational Snapshot</div>
          <div className="ga-metrics">
            {opsEntries.map(([k, x]) => (
              <div key={k} className={k === "open_folio_balance" ? "ga-metric-due" : ""}>
                <span>{labels(k)}</span>
                <strong>{format(k, x)}</strong>
              </div>
            ))}
          </div>
        </div>
      )}

      <div className="ga-chart-card">
        <div className="ga-chart-header">
          <h3>Revenue &amp; Collection Trend</h3>
          <div className="pms-chart-legend" style={{ margin: 0 }}>
            <span>
              <i className="pms-dot departures" /> Issued invoices
            </span>
            <span>
              <i className="pms-dot arrivals" /> Collections
            </span>
          </div>
        </div>

        {daily.length > 0 && hasTrendData ? (
          <div className="ga-chart-scroll">
            <svg
              className="pms-svg-chart"
              viewBox={`0 0 ${chartW} ${chartH}`}
              role="img"
              aria-label="Daily issued invoices and collections chart"
              style={{ minWidth: Math.min(chartW, 560) + "px" }}
            >
              {[0, 0.25, 0.5, 0.75, 1].map((t) => {
                const y = padT + plotH * (1 - t);
                return (
                  <g key={t}>
                    <line
                      x1={padL}
                      x2={chartW - padR}
                      y1={y}
                      y2={y}
                      stroke="currentColor"
                      strokeOpacity="0.12"
                      strokeDasharray={t === 0 ? undefined : "3 3"}
                    />
                    <text
                      x={padL - 8}
                      y={y + 4}
                      textAnchor="end"
                      fontSize="10.5"
                      fill="currentColor"
                      opacity="0.65"
                    >
                      {shortInr(maxVal * t)}
                    </text>
                  </g>
                );
              })}

              {daily.map((d, i) => {
                const inv = Math.max(0, Number(d.invoice_total) || 0);
                const col = Math.max(0, Number(d.collections) || 0);
                const cx = padL + groupW * i + groupW / 2;
                const invH = (inv / maxVal) * plotH;
                const colH = (col / maxVal) * plotH;
                return (
                  <g key={d.day}>
                    <rect
                      x={cx - barW - 2}
                      y={padT + plotH - invH}
                      width={barW}
                      height={Math.max(inv > 0 ? 2 : 0, invH)}
                      rx="3"
                      fill="#D4AF59"
                    >
                      <title>{`${format("day", d.day)} · Issued invoices: ${money(inv)}`}</title>
                    </rect>
                    <rect
                      x={cx + 2}
                      y={padT + plotH - colH}
                      width={barW}
                      height={Math.max(col > 0 ? 2 : 0, colH)}
                      rx="3"
                      fill="var(--brand)"
                    >
                      <title>{`${format("day", d.day)} · Collections: ${money(col)}`}</title>
                    </rect>
                    <text
                      x={cx}
                      y={chartH - 10}
                      textAnchor="middle"
                      fontSize="10.5"
                      fill="currentColor"
                      opacity="0.7"
                    >
                      {String(d.day).slice(8)}/{String(d.day).slice(5, 7)}
                    </text>
                  </g>
                );
              })}
            </svg>
          </div>
        ) : (
          <div className="pms-empty" style={{ margin: 0 }}>
            <BarChart3 size={20} aria-hidden="true" />
            <span>No daily invoice or collection activity in this date range.</span>
          </div>
        )}

        {breakdownTotal > 0 && (
          <>
            <div className="ga-breakdown-bar" role="img" aria-label="Collections, refunds, and open balance breakdown">
              {collectedNum > 0 && (
                <div
                  className="ga-breakdown-seg"
                  style={{ width: (collectedNum / breakdownTotal) * 100 + "%", background: "var(--available)" }}
                  title={`Collections: ${money(collectedNum)}`}
                />
              )}
              {openBalanceNum > 0 && (
                <div
                  className="ga-breakdown-seg"
                  style={{ width: (openBalanceNum / breakdownTotal) * 100 + "%", background: "#D4AF59" }}
                  title={`Open folio balance: ${money(openBalanceNum)}`}
                />
              )}
              {refundsNum > 0 && (
                <div
                  className="ga-breakdown-seg"
                  style={{ width: (refundsNum / breakdownTotal) * 100 + "%", background: "var(--alert)" }}
                  title={`Refunds: ${money(refundsNum)}`}
                />
              )}
            </div>
            <div className="ga-breakdown-legend">
              <span>
                Collections: <strong>{money(collectedNum)}</strong>
              </span>
              <span>
                Open folio balance: <strong>{money(openBalanceNum)}</strong>
              </span>
              <span>
                Refunds: <strong>{money(refundsNum)}</strong>
              </span>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
