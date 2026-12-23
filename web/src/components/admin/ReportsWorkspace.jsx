import { useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { motion } from "motion/react";
import { CalendarCheck2, CircleCheckBig, Download, LockKeyhole, RefreshCw } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { useBillingAction, useKeyed, useTicker } from "../../hooks/useBilling.js";
import { money } from "../../services/apiClient.js";
import { formatTime } from "../../utils/auditTime.js";
import { formatDate, weekday } from "../../utils/displayDate.js";
import { csv, saveBlob } from "../../utils/reportExport.js";
import { addDays, hotelToday } from "../../utils/stay.js";
import { ConfirmDialog, Feedback, Field } from "../staff/WorkspaceUI.jsx";
import { Panel } from "../workspace/Panel.jsx";
import { Empty, Facts, pickWithArrows } from "../frontdesk/parts.jsx";
import { Figures, Problem, Skeleton, methodName, rupees } from "../billing/parts.jsx";
import { MoneyChart, SERIES, buckets } from "./MoneyChart.jsx";

const TABS = [
  ["money", "Money", "/staff/reports"],
  ["closing", "Daily closing", "/staff/reports?view=closing"],
];
const PAGE = 50;

const back = (day, n) => addDays(day, -n);
const download = (rows, name) => saveBlob(new Blob(["\uFEFF", csv(rows)], { type: "text/csv;charset=utf-8" }), `GrandAzure-${name}.csv`);

/** How guests paid: one bar for each method, longest first. */
function Methods({ rows }) {
  const most = Math.max(...rows.map((r) => Number(r.collected)));
  return (
    <ul className="ad-methods">
      {[...rows].sort((a, b) => b.collected - a.collected).map((r) => (
        <li key={r.payment_method}>
          <span>{methodName(r.payment_method)}</span>
          <b>{rupees(r.collected)}</b>
          <i aria-hidden="true">
            <em style={{ width: (Number(r.collected) / most) * 100 + "%" }} />
          </i>
        </li>
      ))}
    </ul>
  );
}

function MoneyReport({ range, setRange, report }) {
  const today = hotelToday();
  const [view, setView] = useState("chart");
  const { from, to } = range;
  const wrong = !from || !to ? "Choose both dates." : to < from ? "The last day must not be before the first." : back(to, 366) > from ? "Choose at most one year." : "";
  const rows = report.data;
  const sum = rows?.[0];
  const days = (rows || []).filter((r) => r.day);
  const methods = (rows || []).filter((r) => r.payment_method);
  const { groups, unit } = buckets(days);
  const quiet = days.every((d) => !Number(d.invoice_total) && !Number(d.collections));
  const presets = [
    ["This month", today.slice(0, 8) + "01", today],
    ["Last 7 days", back(today, 6), today],
    ["Last 30 days", back(today, 29), today],
  ];

  return (
    <>
      <div className="fd-tools">
        <div className="fd-filters">
          <div className="fd-toggle" role="group" aria-label="Period">
            {presets.map(([name, a, b]) => (
              <button key={name} type="button" aria-pressed={from === a && to === b} onClick={() => setRange({ from: a, to: b })}>
                {name}
              </button>
            ))}
          </div>
          <label className="fd-filter">
            <span>From</span>
            <input type="date" value={from} max={to || undefined} onChange={(e) => setRange({ from: e.target.value, to })} />
          </label>
          <label className="fd-filter">
            <span>Until</span>
            <input type="date" value={to} min={from || undefined} onChange={(e) => setRange({ from, to: e.target.value })} />
          </label>
        </div>
      </div>
      {wrong && <p className="rm-note is-bad" role="alert">{wrong}</p>}
      {report.error && <Problem onRetry={report.reload}>{report.error}</Problem>}
      {!wrong && !rows && !report.error && <Skeleton what="the report" lines={6} />}
      {sum && !wrong && (
        <div className="ad-money">
          <Panel
            id="ad-days"
            title={view === "table" ? "Each day" : `Money by ${unit}`}
            className="ad-days"
            aside={
              <div className="ad-days-tools">
                <div className="ws-series">
                  {SERIES.map(({ key, name }) => (
                    <span key={key}>
                      <i className={"is-" + key} aria-hidden="true" /> {name}
                    </span>
                  ))}
                </div>
                <div className="fd-toggle" role="group" aria-label="Show as">
                  {[["chart", "Chart"], ["table", "Table"]].map(([key, name]) => (
                    <button key={key} type="button" aria-pressed={view === key} onClick={() => setView(key)}>
                      {name}
                    </button>
                  ))}
                </div>
              </div>
            }
          >
            {quiet ? (
              <p className="ws-hint ad-quiet">Nothing was invoiced or received in this period.</p>
            ) : view === "chart" ? (
              <MoneyChart groups={groups} />
            ) : (
              <div className="ad-table" tabIndex={0} role="region" aria-label="Money each day">
                <table>
                  <thead>
                    <tr>
                      <th scope="col">Day</th>
                      <th scope="col">Invoiced</th>
                      <th scope="col">Received</th>
                    </tr>
                  </thead>
                  <tbody>
                    {[...days].reverse().map((d) => (
                      <tr key={d.day}>
                        <th scope="row">
                          {weekday(d.day)}, {formatDate(d.day)}
                        </th>
                        <td>{rupees(d.invoice_total)}</td>
                        <td>{rupees(d.collections)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Panel>

          <aside className="bl-paper ad-statement" aria-labelledby="ad-statement">
            <h2 id="ad-statement">Statement</h2>
            <Figures
              rows={[
                ["Invoiced", rupees(sum.invoice_total)],
                ["Received", rupees(sum.collections)],
                ["Refunded", rupees(sum.refunds)],
                ["Kept after refunds", rupees(sum.net_collections), "balance"],
              ]}
            />
            <h3>How guests paid</h3>
            {methods.length ? <Methods rows={methods} /> : <p className="bl-quiet">No payments in this period.</p>}
          </aside>

          <section className="ws-panel ws-summary ad-strip" aria-labelledby="ad-strip">
            <h2 id="ad-strip">Rooms and open bills</h2>
            <dl>
              {[
                ["Nights stayed", Number(sum.recorded_stay_nights).toLocaleString("en-IN"), "In this period"],
                ["Average per night", sum.room_rate_per_stay_night == null ? "–" : rupees(sum.room_rate_per_stay_night), "Room price, before tax"],
                ["Open bills", sum.open_folios, "Now"],
                ["Still to be paid", sum.open_folio_balance == null ? "–" : rupees(sum.open_folio_balance), sum.balance_scope ? "Too many open bills to add up" : "On open bills, now"],
                ["Rooms occupied", `${sum.current_occupied_rooms} of ${sum.current_rooms}`, "Now"],
              ].map(([name, value, note]) => (
                <div key={name} className="ws-figure">
                  <dt>{name}</dt>
                  <dd>
                    <strong>{value}</strong>
                    <small>{note}</small>
                  </dd>
                </div>
              ))}
            </dl>
          </section>
        </div>
      )}
    </>
  );
}

const paise = (v) => Math.round(Number(v) * 100);

function Closing({ data, offset, setOffset, action, onAsk }) {
  const [counted, setCounted] = useState("");
  const [notes, setNotes] = useState("");
  const rows = data.data;
  const today = hotelToday();
  if (!rows) return data.error ? <Problem onRetry={data.reload}>{data.error}</Problem> : <Skeleton what="the daily closing" lines={6} />;

  const day = rows[0];
  const closed = rows.filter((r) => r.business_date);
  const methods = rows.filter((r) => r.payment_method);
  const shut = day.from > today;
  const gap = counted === "" ? null : paise(counted) - paise(day.net_collections);

  return (
    <div className="ad-closing">
      <article className="bl-paper" aria-labelledby="ad-today">
        <header>
          {shut ? <LockKeyhole size={26} strokeWidth={1.5} aria-hidden="true" /> : <CalendarCheck2 size={26} strokeWidth={1.5} aria-hidden="true" />}
          <div>
            <h2 id="ad-today">{shut ? "Today is closed" : `Close ${weekday(day.from, "long")}`}</h2>
            <p>{shut ? `New payments count towards ${formatDate(day.from)}` : formatDate(day.from)}</p>
          </div>
        </header>
        <Figures
          rows={[
            ["Received", rupees(day.collections)],
            ["Refunded", rupees(day.refunds)],
            ["Money that should be there", rupees(day.net_collections), "balance"],
            ["Invoiced", rupees(day.invoice_total)],
          ]}
        />
        {methods.length > 0 && <Methods rows={methods} />}
        {!shut && (
          <form
            className="ad-close"
            onSubmit={(e) => {
              e.preventDefault();
              if (gap === 0) onAsk({ day: day.from, counted, notes: notes.trim(), done: () => { setCounted(""); setNotes(""); } });
            }}
          >
            <Field title="Money you counted (₹)">
              <input type="number" inputMode="decimal" step="0.01" required value={counted} onChange={(e) => setCounted(e.target.value)} />
            </Field>
            {gap !== null &&
              (gap === 0 ? (
                <p className="bl-settled">
                  <CircleCheckBig size={19} aria-hidden="true" /> It matches
                </p>
              ) : (
                <p className="rm-note is-bad" role="status">
                  {money(Math.abs(gap) / 100)} {gap > 0 ? "more" : "less"} than recorded. Check the payments before closing.
                </p>
              ))}
            <Field title="Note">
              <input required maxLength={240} pattern=".*\S.*" title="Write a short note" placeholder="Who counted, or anything unusual" value={notes} onChange={(e) => setNotes(e.target.value)} />
            </Field>
            <button className="gx-btn gx-gold" disabled={action.busy || (gap !== null && gap !== 0)}>
              <LockKeyhole size={17} aria-hidden="true" /> Close the day
            </button>
          </form>
        )}
      </article>

      <section className="ad-closed" aria-labelledby="ad-closed">
        <h2 id="ad-closed">Closed days</h2>
        {!closed.length && <Empty icon={LockKeyhole} title={offset ? "No earlier closed days." : "No day has been closed yet."} />}
        <ol>
          {closed.map((c) => (
            <li key={c.business_date}>
              <time dateTime={c.business_date}>
                <b>{Number(c.business_date.slice(8))}</b>
                {formatDate(c.business_date).split(" ").slice(1).join(" ")}
              </time>
              <Facts
                rows={[
                  ["Received", rupees(c.collected)],
                  ["Refunded", rupees(c.refunded)],
                  ["Counted", rupees(c.counted), "strong"],
                  ["Invoiced", rupees(c.invoice_total)],
                ]}
              />
              <p>
                {c.notes}
                <small>
                  Closed {formatTime(c.closed_at)} by staff no. {c.actor_id}
                </small>
              </p>
            </li>
          ))}
        </ol>
        {(offset > 0 || closed.length === PAGE) && (
          <div className="ad-turn">
            <button type="button" className="gx-btn gx-outline is-small" disabled={!offset} onClick={() => setOffset(offset - PAGE)}>
              Newer
            </button>
            <button type="button" className="gx-btn gx-outline is-small" disabled={closed.length < PAGE} onClick={() => setOffset(offset + PAGE)}>
              Older
            </button>
          </div>
        )}
      </section>
    </div>
  );
}

/** What came in, what is owed, and the end-of-day count. */
export function ReportsWorkspace() {
  const { call } = useSession();
  const { search } = useLocation();
  const navigate = useNavigate();
  const tab = new URLSearchParams(search).get("view") === "closing" ? "closing" : "money";
  const today = hotelToday();
  const [range, setRange] = useState({ from: today.slice(0, 8) + "01", to: today });
  const [offset, setOffset] = useState(0);
  const [stamp, setStamp] = useState(0);
  const [ask, setAsk] = useState(null);
  const tick = useTicker();
  const tabs = useRef(null);
  const action = useBillingAction(() => setStamp((n) => n + 1));

  const { from, to } = range;
  const valid = from && to && from <= to && back(to, 366) <= from;
  const at = stamp + "." + tick;
  const report = useKeyed(tab === "money" && valid ? `${from}:${to}` : "", (signal) => call(`/operations/analytics?from=${from}&to=${to}`, { signal }), at);
  const closing = useKeyed(tab === "closing" ? "closing" + offset : "", (signal) => call(`/operations/closing?limit=${PAGE}&offset=${offset}`, { signal }), at);
  const shown = tab === "money" ? report : closing;

  return (
    <div className="fd rm bl ad">
      <h1>Reports</h1>
      <div className="fd-bar">
        <div ref={tabs} className="fd-tabs" role="tablist" aria-label="Reports" onKeyDown={pickWithArrows}>
          {TABS.map(([key, name, path]) => (
            <button key={key} type="button" role="tab" data-pick={key} aria-selected={tab === key} aria-controls="ad-view" onClick={() => { action.clear(); navigate(path); }}>
              {name}
              {tab === key && <motion.i layoutId="ad-tab-line" transition={{ duration: 0.22 }} aria-hidden="true" />}
            </button>
          ))}
        </div>
        <div className="fd-bar-end">
          <button
            type="button"
            className="gx-btn gx-outline is-small"
            disabled={!shown.data}
            onClick={() => download(shown.data, tab === "money" ? `money-${from}-to-${to}` : "daily-closing")}
          >
            <Download size={16} aria-hidden="true" /> Download CSV
          </button>
          <button type="button" className="gx-link fd-refresh" disabled={shown.loading} onClick={() => setStamp((n) => n + 1)}>
            <RefreshCw size={16} aria-hidden="true" className={shown.loading ? "is-turning" : undefined} /> Refresh
          </button>
        </div>
      </div>
      <Feedback m={{ error: action.error, message: action.notice }} />
      <div id="ad-view" role="tabpanel" aria-label={TABS.find(([key]) => key === tab)[1]}>
        {tab === "money" ? (
          <MoneyReport range={range} setRange={setRange} report={report} />
        ) : (
          <Closing data={closing} offset={offset} setOffset={setOffset} action={action} onAsk={(q) => { action.begin(); setAsk(q); }} />
        )}
      </div>
      <div className="fd-dialogs">
        <ConfirmDialog
          dialog={
            ask && {
              title: `Close ${formatDate(ask.day)}?`,
              message: `${rupees(ask.counted)} is locked in. Nobody can add or change that day's payments afterwards. New payments count towards the next day.`,
              confirmLabel: "Close the day",
              danger: true,
            }
          }
          busy={action.busy}
          onCancel={() => setAsk(null)}
          onConfirm={() =>
            action.post("close-day", { counted: ask.counted, notes: ask.notes }, `${formatDate(ask.day)} is closed.`).then((saved) => {
              if (saved) ask.done();
              setAsk(null);
            })
          }
        />
      </div>
    </div>
  );
}
