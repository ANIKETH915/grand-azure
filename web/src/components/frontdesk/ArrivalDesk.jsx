import { useEffect, useRef } from "react";
import { Link } from "react-router-dom";
import { AlertTriangle, ChevronLeft, ChevronRight, CircleCheck, ConciergeBell, KeyRound } from "lucide-react";
import { motion } from "motion/react";
import { formatDate, formatStay, nightsText } from "../../utils/displayDate.js";
import { SampleBadge } from "../staff/WorkspaceUI.jsx";
import { stateOf } from "../workspace/RoomMap.jsx";
import { ArchEmblem } from "../workspace/WorkspaceSidebar.jsx";
import { BookingActions } from "./BookingActions.jsx";
import { BookingChip, Empty, Facts, guestsText, PaymentChip, pickWithArrows, Progress } from "./parts.jsx";

const NOT_READY = {
  OCCUPIED: "Another guest is still in this room.",
  CLEANING: "It has to be marked clean before check-in.",
  MAINTENANCE: "It is under repair.",
};

/** The room's own status, which the server checks before it lets anyone in. */
function RoomReady({ room }) {
  if (!room) return null;
  const ready = room.status === "AVAILABLE";
  return (
    <div className={"fd-ready " + (ready ? "is-good" : "is-warn")}>
      {ready ? <CircleCheck size={22} aria-hidden="true" /> : <AlertTriangle size={22} aria-hidden="true" />}
      <div>
        <b>
          Room {room.roomNumber}: {ready ? "ready" : stateOf(room).name.toLowerCase()}
        </b>
        <small>{ready ? "Free for this guest" : NOT_READY[room.status]}</small>
      </div>
      {!ready && (
        <Link className="gx-link" to="/staff/rooms" state={{ room: room.roomNumber }}>
          Open room
        </Link>
      )}
    </div>
  );
}

/** One line of guests to choose from. It scrolls sideways, however many are due. */
function ArrivalPicker({ rows, shown, names, roomName, today, onPick }) {
  const list = useRef(null);
  const at = rows.indexOf(shown);
  useEffect(() => {
    const el = list.current;
    const on = el?.querySelector(".is-on");
    if (on) el.scrollTo({ left: on.offsetLeft - (el.clientWidth - on.offsetWidth) / 2, behavior: "smooth" });
  }, [shown.bookingId]);
  const step = (n) => onPick(rows[at + n].bookingId);

  return (
    <div className="fd-picker">
      <button type="button" className="icon-button" aria-label="Previous guest" disabled={at <= 0} onClick={() => step(-1)}>
        <ChevronLeft size={19} />
      </button>
      <ul ref={list} onKeyDown={pickWithArrows} aria-label="Guests due to arrive">
        {rows.map((b) => (
          <li key={b.bookingId}>
            <button
              type="button"
              data-pick={b.bookingId}
              className={(b === shown ? "is-on" : "") + (b.checkIn < today ? " is-late" : "")}
              aria-pressed={b === shown}
              onClick={() => onPick(b.bookingId)}
            >
              <b>{names.guest(b.customerId)}</b>
              <small>
                {roomName(b)}
                {b.checkIn < today && (b.checkOut > today ? ", late" : ", didn’t arrive")}
              </small>
            </button>
          </li>
        ))}
      </ul>
      <button type="button" className="icon-button" aria-label="Next guest" disabled={at >= rows.length - 1} onClick={() => step(1)}>
        <ChevronRight size={19} />
      </button>
      <span className="fd-picker-count">
        {at + 1} of {rows.length}
      </span>
    </div>
  );
}

/** Arriving: the guest's journey, their arrival pass, and what the desk has to do. */
export function ArrivalDesk({ desk, view }) {
  const { names, today, setDetail } = desk;
  const { rows, shown, filtered, roomOf, roomName, roomType, openDetails } = view;

  if (!rows.length) {
    return <Empty icon={ConciergeBell} title={filtered ? "No arrivals match. Try a different name or room." : "Nobody else is due to arrive."} />;
  }
  const room = roomOf(shown);
  const late = shown.checkIn < today;

  return (
    <div className="fd-arrive">
      <ArrivalPicker rows={rows} shown={shown} names={names} roomName={roomName} today={today} onPick={setDetail} />
      <div className="fd-arrive-main">
        <Progress
          label="Arrival progress"
          steps={[
            { title: "Booking confirmed", note: `#${shown.bookingId}`, state: "done" },
            late
              ? { title: shown.checkOut > today ? "Late" : "Didn’t arrive", note: `Was due ${formatDate(shown.checkIn)}`, state: "warn", icon: AlertTriangle }
              : { title: "Expected today", note: formatDate(shown.checkIn), state: "now", icon: ConciergeBell },
            { title: "Checked in", note: "Not yet", state: "next", icon: KeyRound },
          ]}
        />
        <motion.article
          key={shown.bookingId}
          className="fd-pass"
          aria-label="Arrival pass"
          initial={{ opacity: 0, y: 8 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.24 }}
        >
          <div className="fd-pass-head" aria-hidden="true">
            <ArchEmblem />
          </div>
          <h2>{names.guest(shown.customerId)}</h2>
          <p className="fd-pass-room">{roomName(shown)}</p>
          <p>
            {[roomType(shown), room && `floor ${room.floor}`].filter(Boolean).join(", ")}
          </p>
          <p>
            {formatStay(shown.checkIn, shown.checkOut)}, {nightsText(shown.checkIn, shown.checkOut)}
          </p>
          <Facts
            rows={[
              ["Booking", <>#{shown.bookingId} <SampleBadge kind="bookings" id={shown.bookingId} /></>],
              ["Guests", guestsText(shown.guestCount)],
              ["Status", <BookingChip booking={shown} today={today} />],
              ["Payment", <PaymentChip status={shown.paymentStatus} />],
            ]}
          />
        </motion.article>
      </div>
      <section className="fd-card fd-arrive-side" aria-label="Check-in">
        <h2>Check-in</h2>
        <Facts
          rows={[
            ["Arrives", formatDate(shown.checkIn)],
            ["Leaves", formatDate(shown.checkOut)],
            ["Nights", nightsText(shown.checkIn, shown.checkOut)],
            ["Guests", room ? `${shown.guestCount} (room sleeps ${room.capacity})` : guestsText(shown.guestCount)],
          ]}
        />
        <RoomReady room={room} />
        <BookingActions desk={desk} booking={shown} onDetails={openDetails} stacked />
      </section>
    </div>
  );
}
