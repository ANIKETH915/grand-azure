import { BedDouble, KeyRound, LogOut, Luggage } from "lucide-react";

const R = 31;
const ROUND = 2 * Math.PI * R;

export function OccupancyRing({ percent }) {
  return (
    <svg className="ws-ring" viewBox="0 0 76 76" role="img" aria-label={percent === null ? "Occupancy not known" : `${percent}% occupied`}>
      <circle cx="38" cy="38" r={R} className="ws-ring-track" />
      <circle
        cx="38"
        cy="38"
        r={R}
        className="ws-ring-value"
        strokeDasharray={ROUND}
        strokeDashoffset={ROUND * (1 - Math.min(100, percent || 0) / 100)}
        transform="rotate(-90 38 38)"
      />
      <circle cx="38" cy="38" r="36.200" className="ws-ring-edge" />
      <text x="38" y="43" textAnchor="middle">
        {percent === null ? "—" : percent + "%"}
      </text>
    </svg>
  );
}

function Figure({ name, value, note, tone, icon: Icon, children }) {
  return (
    <div className={"ws-figure is-" + tone}>
      <dt>{name}</dt>
      <dd>
        <strong>{value ?? "—"}</strong>
        <small>{note}</small>
      </dd>
      {Icon && (
        <span className="ws-figure-icon" aria-hidden="true">
          <Icon size={19} strokeWidth={1.7} />
        </span>
      )}
      {children}
    </div>
  );
}

export function OperationalSummary({ data }) {
  const { arrivals, departures, staying, free, occupied, bookingsKnown, roomsKnown, rooms, bookings, today } = data;
  const total = roomsKnown ? rooms.rows.length : 0;
  const percent = total ? Math.round((occupied / total) * 100) : null;
  const late = arrivals.filter((x) => x.checkIn < today).length;
  const unpaid = departures.filter((x) => x.paymentStatus !== "PAID").length;
  const guests = staying.reduce((n, x) => n + (Number(x.guestCount) || 0), 0);
  const waiting = (source) => (source.error ? "Not available" : source.rows ? "Too many to count" : "Loading");
  const b = (value, note) => (bookingsKnown ? { value, note } : { value: "—", note: waiting(bookings) });
  const r = (value, note) => (roomsKnown ? { value, note } : { value: "—", note: waiting(rooms) });

  return (
    <section className="ws-panel ws-summary" aria-labelledby="ws-summary-title">
      <h2 id="ws-summary-title">Operational summary</h2>
      <dl>
        <Figure name="Arriving" tone="good" icon={Luggage} {...b(arrivals.length, late ? `${late} late` : "Expected today")} />
        <Figure name="Leaving" tone="gold" icon={LogOut} {...b(departures.length, unpaid ? `${unpaid} not settled` : "Due out today")} />
        <Figure name="Staying now" tone="info" icon={KeyRound} {...b(staying.length, `${guests} ${guests === 1 ? "guest" : "guests"} in the hotel`)} />
        <Figure name="Rooms free" tone="good" icon={BedDouble} {...r(free, `of ${total} ${total === 1 ? "room" : "rooms"}`)} />
        <Figure
          name="Occupancy"
          tone="info"
          {...r(percent === null ? "—" : percent + "%", total ? `${occupied} of ${total} occupied` : "No rooms added yet")}
        >
          <OccupancyRing percent={percent} />
        </Figure>
      </dl>
    </section>
  );
}
