import { Link } from "react-router-dom";
import { ArrowRight } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { useKeyed, useTicker } from "../../hooks/useBilling.js";
import { formatDate } from "../../utils/displayDate.js";
import { Problem, rupees } from "../billing/parts.jsx";

/** Today's money at a glance, for administrators. The figures are the server's own. */
export function ManagerSummary({ today }) {
  const { call } = useSession();
  const { data, error, reload } = useKeyed("today", (signal) => call("/operations/closing?limit=1", { signal }), useTicker());
  const day = data?.[0];
  const closed = day && day.from > today;
  const value = (v) => (day ? (v == null ? "–" : rupees(v)) : <span className="ws-shimmer" />);

  return (
    <section className="ws-panel ws-summary ad-strip ad-today" aria-labelledby="ad-day">
      <h2 id="ad-day">
        {closed ? `Money for ${formatDate(day.from)}. Today is closed.` : "Money today"}
        <Link className="ws-more" to="/staff/reports?view=closing">
          Daily closing <ArrowRight size={15} aria-hidden="true" />
        </Link>
      </h2>
      {error && !day ? (
        <Problem onRetry={reload}>{error}</Problem>
      ) : (
        <dl>
          {[
            ["Received", value(day?.collections)],
            ["Refunded", value(day?.refunds)],
            ["Invoiced", value(day?.invoice_total)],
            ["Still to be paid", value(day?.open_folio_balance), day && `On ${day.open_folios} open ${Number(day.open_folios) === 1 ? "bill" : "bills"}`],
          ].map(([name, amount, note]) => (
            <div key={name} className="ws-figure">
              <dt>{name}</dt>
              <dd>
                <strong>{amount}</strong>
                {note && <small>{note}</small>}
              </dd>
            </div>
          ))}
        </dl>
      )}
    </section>
  );
}
