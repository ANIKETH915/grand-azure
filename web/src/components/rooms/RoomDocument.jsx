import { Link } from "react-router-dom";
import { CalendarPlus, ClipboardPlus, DoorOpen, NotebookText, PencilLine, Sparkles, Wrench } from "lucide-react";
import { label, money } from "../../services/apiClient.js";
import { formatStay } from "../../utils/displayDate.js";
import { useRoomStay } from "../../hooks/useHotelRooms.js";
import { Facts } from "../frontdesk/parts.jsx";
import { CornerFrame, Flourish, RoomSign, StateChip, isOpen, roomState, sleepsText } from "./parts.jsx";

/** Everything known about one room, and what can be done with it now. */
export function RoomDocument({ room, tasks, repairs, stamp, busy, framed, onReady, onAddTask, onOpenTasks, manage }) {
  const { stay, inside, error, loading } = useRoomStay(room, stamp);
  const mine = (list) => (list || []).filter((t) => t.room_number === room.roomNumber && isOpen(t)).length;
  const cleaning = mine(tasks);
  const repair = mine(repairs);
  const type = label(room.roomType);
  const openLink = (count, view) =>
    count > 0 && (
      <button type="button" className="gx-link" onClick={() => onOpenTasks(view, room)}>
        {count} open
      </button>
    );
  const booking = stay && (
    <Link className="gx-link" to={"/staff/front-desk?booking=" + stay.booking_id}>
      #{stay.booking_id}
    </Link>
  );

  return (
    <article className={"rm-doc" + (framed ? " is-framed" : "")}>
      {framed ? (
        <>
          <CornerFrame />
          <header className="rm-crown">
            <Flourish />
            <h2>Room {room.roomNumber}</h2>
            <Flourish />
          </header>
          <p className="rm-doc-type">{type}</p>
        </>
      ) : (
        <RoomSign title={"Room " + room.roomNumber} note={type} />
      )}
      <Facts
        className="rm-facts"
        rows={[
          ["Capacity", sleepsText(room.capacity)],
          ["Nightly rate", money(room.price)],
          ["Status", <StateChip key="s" state={roomState(room.status)} />],
          stay && [inside ? "Guest" : "Next guest", stay.guest],
          stay && ["Booking", booking],
          stay && ["Stay", formatStay(stay.check_in, stay.check_out)],
          ["Cleaning tasks", openLink(cleaning, "housekeeping")],
          ["Repairs", openLink(repair, "repairs")],
        ].filter((r) => r && r[1] !== false)}
      />
      {loading && <span className="ws-shimmer rm-wait" role="status"><span className="sr-only">Looking up bookings</span></span>}
      {error && <p className="rm-note is-bad" role="alert">Bookings for this room could not be loaded. {error}</p>}
      {room.status === "CLEANING" && repair > 0 && (
        <p className="rm-note">Finish the open repair first. A room can’t be marked clean before that.</p>
      )}
      <div className="rm-actions">
        {inside && stay && (
          <Link className="gx-btn gx-gold" to={"/staff/front-desk?booking=" + stay.booking_id}>
            <NotebookText size={17} aria-hidden="true" /> Open booking
          </Link>
        )}
        {room.status === "CLEANING" && (
          <button type="button" className="gx-btn gx-gold" disabled={busy} onClick={() => onReady(room)}>
            <Sparkles size={17} aria-hidden="true" /> Mark clean
          </button>
        )}
        {room.status === "AVAILABLE" && (
          <Link className="gx-btn gx-gold" to="/staff/front-desk?new=1">
            <CalendarPlus size={17} aria-hidden="true" /> New booking
          </Link>
        )}
        <button type="button" className="gx-btn gx-outline" disabled={busy} onClick={() => onAddTask(room)}>
          <ClipboardPlus size={17} aria-hidden="true" /> Add a task
        </button>
      </div>
      {manage && (
        <div className="rm-manage" role="group" aria-label={"Manage room " + room.roomNumber}>
          <button type="button" className="gx-link" disabled={busy} onClick={() => manage({ type: "room", room })}>
            <PencilLine size={16} aria-hidden="true" /> Edit room
          </button>
          {["AVAILABLE", "CLEANING"].includes(room.status) && (
            <button type="button" className="gx-link is-danger" disabled={busy} onClick={() => manage({ type: "hold", room })}>
              <Wrench size={16} aria-hidden="true" /> Take out of use
            </button>
          )}
          {room.status === "MAINTENANCE" && (
            <button type="button" className="gx-link" disabled={busy} onClick={() => manage({ type: "release", room })}>
              <DoorOpen size={16} aria-hidden="true" /> Bring back into use
            </button>
          )}
        </div>
      )}
    </article>
  );
}
