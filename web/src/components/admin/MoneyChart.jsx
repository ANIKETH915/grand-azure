import { money } from "../../services/apiClient.js";
import { formatDate, formatStay } from "../../utils/displayDate.js";
import { useTooltip } from "../workspace/Tooltip.jsx";

export const SERIES = [
  { key: "invoiced", name: "Invoiced" },
  { key: "received", name: "Received" },
];

/** Every day on a short report; whole weeks or months on a longer one, so bars stay readable. */
export function buckets(days) {
  const size = days.length <= 31 ? 1 : days.length <= 120 ? 7 : 0;
  const groups = [];
  for (const [i, d] of days.entries()) {
    const key = size ? Math.floor(i / size) : d.day.slice(0, 7);
    if (groups.at(-1)?.key !== key) groups.push({ key, from: d.day, to: d.day, invoiced: 0, received: 0 });
    const g = groups.at(-1);
    g.to = d.day;
    g.invoiced += Number(d.invoice_total);
    g.received += Number(d.collections);
  }
  return { groups, unit: size === 1 ? "day" : size === 7 ? "week" : "month" };
}

function short(n) {
  if (n >= 1e7) return `₹${+(n / 1e7).toFixed(1)} cr`;
  if (n >= 1e5) return `₹${+(n / 1e5).toFixed(1)} L`;
  if (n >= 1000) return `₹${+(n / 1000).toFixed(1)}k`;
  return `₹${n}`;
}

function scale(max) {
  const power = 10 ** Math.floor(Math.log10(Math.max(1, max / 4)));
  const step = [1, 2, 2.5, 5, 10].map((n) => n * power).find((s) => max / s <= 4);
  const top = Math.max(step, Math.ceil(max / step) * step);
  return Array.from({ length: Math.round(top / step) + 1 }, (_, i) => i * step);
}

export function MoneyChart({ groups }) {
  const { tip, bubble } = useTooltip();
  const lines = scale(Math.max(...groups.flatMap((g) => [g.invoiced, g.received])));
  const top = lines.at(-1);
  // Only as many dates as fit without touching.
  const every = Math.ceil(groups.length / 11);
  return (
    <div className="ad-chart">
      <div className="ad-grid" aria-hidden="true">
        {lines.map((n) => (
          <span key={n} style={{ bottom: (n / top) * 100 + "%" }}>
            <small>{short(n)}</small>
          </span>
        ))}
      </div>
      <ol>
        {groups.map((g, i) => {
          const when = g.from === g.to ? formatDate(g.from) : formatStay(g.from, g.to);
          return (
            <li key={g.from}>
              <div
                tabIndex={0}
                role="img"
                aria-label={`${when}: ${money(g.invoiced)} invoiced, ${money(g.received)} received`}
                {...tip(
                  <>
                    <b>{when}</b>
                    <span>{money(g.invoiced)} invoiced</span>
                    <span>{money(g.received)} received</span>
                  </>,
                  g.from
                )}
              >
                {SERIES.map(({ key }) => (
                  <i key={key} className={"is-" + key} style={{ height: (g[key] / top) * 100 + "%" }} />
                ))}
              </div>
              {i % every === 0 && <small>{formatDate(g.from).slice(0, -5)}</small>}
            </li>
          );
        })}
      </ol>
      {bubble}
    </div>
  );
}
