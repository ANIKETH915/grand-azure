import { formatDate, formatStay, weekday } from "../../utils/displayDate.js";
import { DataState, Panel } from "./Panel.jsx";
import { useTooltip } from "./Tooltip.jsx";

const SERIES = [
  { key: "in", name: "Arrivals" },
  { key: "out", name: "Departures" },
];

/** Whole-number grid lines, with a little headroom so a single booking never fills the chart. */
function scale(max) {
  const step = [1, 2, 5, 10, 20, 50, 100, 200, 500].find((s) => max / s <= 4) || 1000;
  const top = Math.max(2, Math.ceil(max / step) * step);
  return { top, lines: Array.from({ length: Math.floor(top / step) + 1 }, (_, i) => i * step) };
}

export function ForecastChart({ data }) {
  const { schedule, bookings, bookingsKnown } = data;
  const { tip, bubble } = useTooltip();
  const { top, lines } = scale(Math.max(...schedule.flatMap((d) => [d.in, d.out])));
  const quiet = schedule.every((d) => !d.in && !d.out);

  return (
    <Panel
      id="ws-forecast"
      eyebrow={formatStay(schedule[0].day, schedule[6].day)}
      title="Seven-day forecast"
      className="ws-forecast"
      aside={
        <div className="ws-series">
          {SERIES.map(({ key, name }) => (
            <span key={key} className={"is-" + key}>
              <i aria-hidden="true" />
              {name}
            </span>
          ))}
        </div>
      }
    >
      <DataState data={bookings} what="bookings" lines={2} />
      {bookingsKnown &&
        (quiet ? (
          <p className="ws-hint">No arrivals or departures are booked for the next seven days.</p>
        ) : (
          <div className="ws-chart">
            <div className="ws-grid" aria-hidden="true">
              {lines.map((n) => (
                <span key={n} style={{ bottom: (n / top) * 100 + "%" }}>
                  <small>{n}</small>
                </span>
              ))}
            </div>
            <ol>
              {schedule.map((d, i) => (
                <li key={d.day} className={i === 0 ? "is-today" : ""}>
                  <div
                    className="ws-day"
                    tabIndex={0}
                    role="img"
                    aria-label={`${weekday(d.day, "long")}, ${formatDate(d.day)}: ${d.in} arriving, ${d.out} leaving`}
                    {...tip(
                      <>
                        <b>{i === 0 ? "Today" : `${weekday(d.day, "long")}, ${formatDate(d.day).slice(0, -5)}`}</b>
                        <span>{d.in} arriving</span>
                        <span>{d.out} leaving</span>
                      </>,
                      d.day
                    )}
                  >
                    <div className="ws-bars">
                      {SERIES.map(({ key }) => (
                        <i key={key} className={"is-" + key} style={{ height: (d[key] / top) * 100 + "%" }} />
                      ))}
                    </div>
                    <span className="ws-date">
                      <b>{i === 0 ? "Today" : weekday(d.day)}</b> {Number(d.day.slice(8))}
                    </span>
                  </div>
                </li>
              ))}
            </ol>
          </div>
        ))}
      {bubble}
    </Panel>
  );
}
