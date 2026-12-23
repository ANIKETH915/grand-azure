import { Search, SlidersHorizontal } from "lucide-react";
import { label } from "../../services/apiClient.js";

/** One bordered control with its name inside, so a row of filters stays compact. */
function Filter({ title, wide = false, icon: Icon, children }) {
  return (
    <label className={"fd-filter" + (wide ? " is-wide" : "")}>
      {Icon && <Icon size={16} aria-hidden="true" />}
      <span className={Icon ? "sr-only" : undefined}>{title}</span>
      {children}
    </label>
  );
}

const DateFilter = ({ title, value, onChange }) => (
  <Filter title={title}>
    <input type="date" value={value} onChange={(e) => onChange(e.target.value)} />
  </Filter>
);

export function BookingFilters({ desk }) {
  const { tab, query, setQuery, from, setFrom, to, setTo, statusFilter, setStatusFilter, clearFilters } = desk;
  const ledger = tab === "reservations";
  const active = query || (ledger && (from || to || statusFilter));
  return (
    <div className="fd-filters" role="search" aria-label="Filter bookings">
      <Filter title="Find a booking" wide icon={Search}>
        <input type="search" value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Guest, room or booking number" />
      </Filter>
      {ledger && (
        <>
          <DateFilter title="Arriving from" value={from} onChange={setFrom} />
          <DateFilter title="Arriving until" value={to} onChange={setTo} />
          <Filter title="Status">
            <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
              <option value="">Any</option>
              {["CONFIRMED", "CHECKED_IN", "CHECKED_OUT", "CANCELLED"].map((s) => (
                <option key={s} value={s}>
                  {label(s)}
                </option>
              ))}
            </select>
          </Filter>
        </>
      )}
      {active && (
        <button type="button" className="gx-link" onClick={clearFilters}>
          Clear
        </button>
      )}
    </div>
  );
}

export function ArchiveFilters({ desk }) {
  const { history, histScope, changeScope, years, showExactDates, setShowExactDates, resetHistory } = desk;
  const f = history.filters;
  const set = (key) => (value) => history.updateFilter({ [key]: value });
  return (
    <div className="fd-filters" role="search" aria-label="Filter past stays">
      <Filter title="Find a stay" wide icon={Search}>
        <input type="search" value={f.q} onChange={(e) => set("q")(e.target.value)} placeholder="Guest, phone, room or booking number" />
      </Filter>
      <Filter title="Status">
        <select value={f.status} onChange={(e) => set("status")(e.target.value)}>
          <option value="">Any</option>
          <option value="CHECKED_OUT">Checked out</option>
          <option value="CONFIRMED">Confirmed</option>
          <option value="CHECKED_IN">Checked in</option>
          <option value="CANCELLED">Cancelled</option>
        </select>
      </Filter>
      <Filter title="When">
        <select value={histScope} onChange={(e) => changeScope(e.target.value)}>
          <option value="all">Any time</option>
          <option value="year">A year</option>
          <option value="range">Between two dates</option>
        </select>
      </Filter>
      {histScope === "year" && (
        <Filter title="Year">
          <select value={f.year} onChange={(e) => set("year")(e.target.value)}>
            {years.map((y) => (
              <option key={y} value={String(y)}>
                {y}
              </option>
            ))}
          </select>
        </Filter>
      )}
      {histScope === "range" && (
        <>
          <DateFilter title="From" value={f.from} onChange={set("from")} />
          <DateFilter title="To" value={f.to} onChange={set("to")} />
        </>
      )}
      {showExactDates && (
        <>
          <DateFilter title="Arrived on" value={f.checkIn} onChange={set("checkIn")} />
          <DateFilter title="Left on" value={f.checkOut} onChange={set("checkOut")} />
        </>
      )}
      <button type="button" className="gx-link" aria-expanded={showExactDates} onClick={() => setShowExactDates((v) => !v)}>
        <SlidersHorizontal size={15} aria-hidden="true" /> {showExactDates ? "Fewer filters" : "More filters"}
      </button>
      <button type="button" className="gx-link" onClick={resetHistory}>
        Clear
      </button>
    </div>
  );
}
