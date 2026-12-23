import { useEffect, useRef, useState } from "react";
import { CalendarDays, ChevronLeft, ChevronRight, X } from "lucide-react";
import { money } from "../../services/apiClient.js";
import { addDays } from "../../utils/stay.js";
import { formatStay, nightsText, weekday } from "../../utils/displayDate.js";
import { byNumber } from "../workspace/RoomMap.jsx";
import { BookingActions } from "./BookingActions.jsx";
import { BookingChip, bookingState, Empty, Facts, PaymentChip } from "./parts.jsx";

const KINDS = [
  ["confirmed", "Confirmed"],
  ["in", "Checked in"],
  ["out", "Checked out"],
  ["late", "Late or didn’t arrive"],
];
const WIDTH = 300;

/** The first morning the room is free again. A guest who left early frees it early; every stay shows at least one night. */
function freeFrom(b) {
  const held = b.roomHeldUntil || b.checkOut;
  const first = addDays(b.checkIn, 1);
  return held > first ? held : first;
}

/** Puts stays that overlap in one room on separate lines, so none is hidden. */
function lanes(stays) {
  const ends = [];
  return stays
    .sort((a, b) => a.checkIn.localeCompare(b.checkIn))
    .map((b) => {
      let lane = ends.findIndex((end) => end <= b.checkIn);
      if (lane < 0) lane = ends.length;
      ends[lane] = freeFrom(b);
      return [b, lane + 1];
    });
}

/** The chosen booking, beside its block. */
function Popover({ spot, onClose, children }) {
  const ref = useRef(null);
  const [top, setTop] = useState(spot.bottom + 8);
  const close = useRef(onClose);
  close.current = onClose;

  useEffect(() => {
    const el = ref.current;
    const h = el.offsetHeight;
    // Below the block if it fits, otherwise above it, and always inside the window.
    const below = spot.bottom + 8;
    setTop(Math.max(8, below + h < window.innerHeight - 8 ? below : Math.min(spot.top - h - 8, window.innerHeight - h - 8)));
    el.focus({ preventScroll: true });
    const from = spot.el;
    const locked = () => document.body.classList.contains("ga-locked");
    const onKey = (e) => {
      if (e.key !== "Escape" || locked()) return;
      close.current();
      from.focus({ preventScroll: true });
    };
    const onDown = (e) => !locked() && !el.contains(e.target) && !e.target.closest?.("[data-pick]") && close.current();
    const onMove = (e) => !locked() && !el.contains(e.target) && close.current();
    document.addEventListener("keydown", onKey);
    document.addEventListener("mousedown", onDown);
    window.addEventListener("scroll", onMove, true);
    window.addEventListener("resize", onMove);
    return () => {
      document.removeEventListener("keydown", onKey);
      document.removeEventListener("mousedown", onDown);
      window.removeEventListener("scroll", onMove, true);
      window.removeEventListener("resize", onMove);
    };
  }, [spot]);

  const left = Math.min(Math.max(8, spot.left), window.innerWidth - WIDTH - 8);
  return (
    <div ref={ref} className="fd-popover" role="dialog" aria-label="Selected booking" tabIndex={-1} style={{ left, top, width: WIDTH }}>
      <button type="button" className="icon-button" aria-label="Close" onClick={onClose}>
        <X size={18} />
      </button>
      {children}
    </div>
  );
}

/** Which days the calendar shows. It starts at the "Arriving from" date, or today. */
export function useCalendarRange(desk) {
  const [span, setSpan] = useState(() => (window.innerWidth < 760 ? 7 : 14));
  const [moved, setMoved] = useState(0);
  const home = desk.from || desk.today;
  useEffect(() => setMoved(0), [desk.from]);
  const start = addDays(home, moved);
  return { span, setSpan, days: Array.from({ length: span }, (_, i) => addDays(start, i)), move: setMoved, moved };
}

function CalendarControls({ range }) {
  const { span, setSpan, days, move, moved } = range;
  return (
    <div className="fd-calnav">
      <div className="fd-toggle" role="group" aria-label="Days shown">
        {[
          [7, "1 week"],
          [14, "2 weeks"],
        ].map(([n, name]) => (
          <button key={n} type="button" aria-pressed={span === n} onClick={() => setSpan(n)}>
            {name}
          </button>
        ))}
      </div>
      <button type="button" className="icon-button" aria-label="Earlier dates" onClick={() => move((v) => v - span)}>
        <ChevronLeft size={19} />
      </button>
      <b aria-live="polite">{formatStay(days[0], days.at(-1))}</b>
      <button type="button" className="icon-button" aria-label="Later dates" onClick={() => move((v) => v + span)}>
        <ChevronRight size={19} />
      </button>
      {moved !== 0 && (
        <button type="button" className="gx-link" onClick={() => move(0)}>
          Back to start
        </button>
      )}
    </div>
  );
}

/** The booking calendar: one line per room, one block per stay. */
export function ReservationCalendar({ desk, view, range }) {
  const { names, today, detail, setDetail } = desk;
  const { rows, filtered, rooms, roomOf, roomName, roomType, openDetails } = view;
  const [spot, setSpot] = useState(null);
  const { days } = range;
  const end = addDays(days.at(-1), 1);
  const stays = rows.filter((b) => b.bookingStatus !== "CANCELLED" && b.checkIn < end && freeFrom(b) > days[0]);

  // Every room has a line. While filtering, only the rooms with a matching stay do.
  const known = [...(rooms.rows || [])].sort(byNumber);
  const lines = [
    ...known.filter((r) => !filtered || stays.some((b) => b.roomId === r.roomId)).map((r) => ({ id: r.roomId, name: r.roomNumber })),
    ...[...new Set(stays.filter((b) => !roomOf(b)).map((b) => b.roomId))].map((id) => ({ id, name: names.room(id) })),
  ];
  const chosen = spot && stays.find((b) => b.bookingId === detail);
  const close = () => setSpot(null);
  const range0 = days[0];
  useEffect(() => setSpot(null), [range0, days.length]);

  return (
    <section className="fd-card fd-calendar" aria-label="Booking calendar">
      <CalendarControls range={range} />
      {!lines.length && (
        <Empty icon={CalendarDays} title={filtered ? "No bookings match in these dates." : "No rooms or bookings to show yet."} />
      )}
      <div className="fd-cal" hidden={!lines.length} style={{ "--days": days.length }} tabIndex={0} role="region" aria-label="Rooms by day">
        <div className="fd-cal-head">
          <span>Room</span>
          <ol>
            {days.map((d) => (
              <li key={d} className={d === today ? "is-today" : ""}>
                <small>{weekday(d)}</small>
                <b>{Number(d.slice(8))}</b>
                {d === today && <em>Today</em>}
              </li>
            ))}
          </ol>
        </div>
        {lines.map((line) => {
          const placed = lanes(stays.filter((b) => b.roomId === line.id));
          const now = days.indexOf(today);
          return (
            <div className="fd-cal-row" key={line.id}>
              <span>{line.name}</span>
              <div>
                {now >= 0 && <i className="fd-cal-now" style={{ "--now": now }} aria-hidden="true" />}
                {placed.map(([b, lane]) => {
                  const first = days.indexOf(b.checkIn);
                  const last = days.indexOf(freeFrom(b));
                  const s = bookingState(b, today);
                  const who = names.guest(b.customerId);
                  return (
                    <button
                      key={b.bookingId}
                      type="button"
                      data-pick={b.bookingId}
                      className={"fd-block is-" + s.key + (first < 0 ? " from-before" : "") + (last < 0 && freeFrom(b) !== end ? " goes-on" : "") + (chosen === b ? " is-on" : "")}
                      style={{ gridColumn: `${first < 0 ? 1 : first + 1} / ${last < 0 ? days.length + 1 : last + 1}`, gridRow: lane }}
                      title={`${who}, ${formatStay(b.checkIn, b.checkOut)}`}
                      aria-label={`${who}, ${roomName(b)}, ${formatStay(b.checkIn, b.checkOut)}, ${s.text}`}
                      aria-expanded={chosen === b}
                      onClick={(e) => {
                        const r = e.currentTarget.getBoundingClientRect();
                        setDetail(b.bookingId);
                        setSpot({ left: Math.max(r.left, 0), top: r.top, bottom: r.bottom, el: e.currentTarget });
                      }}
                    >
                      <b>{who}</b>
                      <small>{s.text}</small>
                    </button>
                  );
                })}
              </div>
            </div>
          );
        })}
      </div>
      <ul className="fd-cal-legend" aria-label="Colours">
        {KINDS.map(([key, name]) => (
          <li key={key}>
            <i className={"fd-block is-" + key} aria-hidden="true" /> {name}
          </li>
        ))}
      </ul>

      {chosen && (
        <Popover spot={spot} onClose={close}>
          <p className="fd-ref">Booking #{chosen.bookingId}</p>
          <h2>{names.guest(chosen.customerId)}</h2>
          <div className="fd-chips">
            <BookingChip booking={chosen} today={today} />
            <PaymentChip status={chosen.paymentStatus} />
          </div>
          <Facts
            rows={[
              ["Room", [roomName(chosen).replace(/^Room /, ""), roomType(chosen)].filter(Boolean).join(", ")],
              ["Stay", formatStay(chosen.checkIn, chosen.checkOut)],
              ["Nights", nightsText(chosen.checkIn, chosen.checkOut)],
              ["Room total", money(chosen.totalAmount)],
            ]}
          />
          <BookingActions desk={desk} booking={chosen} bill={view.bill.bill} onDetails={openDetails} />
        </Popover>
      )}
    </section>
  );
}
