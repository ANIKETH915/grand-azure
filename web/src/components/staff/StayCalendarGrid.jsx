import { nextDay } from "../../utils/stay.js";
export function Calendar({
  rows,
  filters,
  selected,
  choose
}) {
  const days = [];
  for (let d = filters.from; d < filters.to && days.length < 31; d = nextDay(d)) days.push(d);
  return <div className="ga-calendar" tabIndex={0}><div
    className="ga-calendar-grid"
    style={{
      gridTemplateColumns: `150px repeat(${Math.max(1, days.length)}, minmax(58px,1fr))`
    }}><strong>Room / stay</strong>{days.map(d => <strong
      key={d}>{d.slice(8)}/{d.slice(5, 7)}</strong>)}{rows.map((r, i) => <div
      className="ga-calendar-row"
      key={i}><span>{r.room_number} · #{r.booking_id}</span>{days.map(d => <button
      type="button"
      key={d}
      title={r.guest + ' · ' + r.booking_status}
      aria-label={r.guest + ' ' + d}
      disabled={!(d >= r.check_in && d < r.check_out)}
      className={d >= r.check_in && d < r.check_out ? 'ga-stay ' + (selected === i ? 'ga-selected' : '') : ''}
      onClick={() => choose(i)}>{d >= r.check_in && d < r.check_out ? '•' : ''}</button>)}</div>)}</div></div>;
}
