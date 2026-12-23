import { useState } from "react";
import { Link } from "react-router-dom";
import { ArrowRight } from "lucide-react";
import { label } from "../../services/apiClient.js";
import { formatDate } from "../../utils/displayDate.js";
import { DataState, Panel, StatusChip } from "./Panel.jsx";
import { useTooltip } from "./Tooltip.jsx";

const STATES = {
  AVAILABLE: { name: "Available", tone: "good" },
  OCCUPIED: { name: "Occupied", tone: "info" },
  CLEANING: { name: "Cleaning", tone: "warn" },
  MAINTENANCE: { name: "Under repair", tone: "bad" },
};
export const stateOf = (room) => STATES[room.status] || { name: label(room.status), tone: "plain" };
export const byNumber = (a, b) => String(a.roomNumber).localeCompare(String(b.roomNumber), undefined, { numeric: true });

export function DoorIcon() {
  return (
    <svg className="ws-door-icon" viewBox="0 0 34 42" fill="none" stroke="currentColor" aria-hidden="true">
      <path d="M2.500 40.500V17a14.500 14.500 0 0 1 29 0v23.500" strokeWidth="1.300" />
      <path d="M6.500 40.500V17.500a10.500 10.500 0 0 1 21 0v23z" strokeWidth="1" className="ws-door-leaf" />
      <path d="M10 18.500a7 7 0 0 1 14 0v5H10zM10 27h14v9.500H10z" strokeWidth=".8" />
      <path d="M0 40.700h34" strokeWidth="1.400" />
      <circle cx="25.300" cy="27.500" r="1" fill="currentColor" stroke="none" />
    </svg>
  );
}

/** Who is in a room, or due in it, from the bookings already on this page. */
function occupantNote(room, { staying, arrivals, names, today }) {
  if (names.loading) return "";
  const inside = staying.find((x) => x.roomId === room.roomId);
  if (inside) {
    return `${names.guest(inside.customerId)}, ${inside.checkOut <= today ? "due out today" : "until " + formatDate(inside.checkOut)}`;
  }
  const due = arrivals.find((x) => x.roomId === room.roomId);
  return due ? `Expecting ${names.guest(due.customerId)}` : "";
}

function RoomTile({ room, note, wide, dim, tip }) {
  const state = stateOf(room);
  const type = `${label(room.roomType)}, sleeps ${room.capacity}`;
  const link = {
    to: "/staff/rooms",
    state: { room: room.roomNumber },
    "aria-label": `Room ${room.roomNumber}, ${state.name}. ${type}.${note ? " " + note + "." : ""}`,
  };
  if (wide) {
    return (
      <Link className={"ws-room is-" + state.tone + (dim ? " is-dim" : "")} {...link}>
        <DoorIcon />
        <span>
          <span className="ws-room-top">
            <b>Room {room.roomNumber}</b>
            <StatusChip tone={state.tone}>{state.name}</StatusChip>
          </span>
          <small>{type}</small>
          {note && <small>{note}</small>}
        </span>
      </Link>
    );
  }
  return (
    <Link
      className={"ws-door is-" + state.tone + (dim ? " is-dim" : "")}
      {...link}
      {...tip(
        <>
          <b>Room {room.roomNumber}</b>
          <span>{state.name}</span>
          <span>{type}</span>
          {note && <span>{note}</span>}
        </>,
        room.roomId
      )}
    >
      <span>{room.roomNumber}</span>
    </Link>
  );
}

/** The hotel drawn floor by floor from the rooms it really has. */
export function RoomMap({ data }) {
  const { rooms, occupied, roomsKnown } = data;
  const [only, setOnly] = useState("");
  const { tip, bubble } = useTooltip();
  const all = rooms.rows || [];
  const floors = [...new Set(all.map((r) => r.floor))].sort((a, b) => b - a);
  // A small hotel has room for a full card per room; a bigger one gets a door per room.
  const wide = all.length <= 8 && floors.every((f) => all.filter((r) => r.floor === f).length <= 2);
  const plural = (n, word) => `${n} ${word}${n === 1 ? "" : "s"}`;

  return (
    <Panel
      id="ws-rooms"
      eyebrow={all.length ? `${plural(all.length, "room")} on ${plural(floors.length, "floor")}` : "Floor by floor"}
      title="Room map"
      className="ws-map"
      aside={
        <Link className="ws-more" to="/staff/rooms">
          Manage rooms <ArrowRight size={15} aria-hidden="true" />
        </Link>
      }
    >
      <DataState data={rooms} what="rooms" lines={5} />
      {rooms.rows && !all.length && <p className="ws-hint">No rooms have been added yet.</p>}
      {all.length > 0 && (
        <>
          <ol className={"ws-floors" + (all.length > 60 ? " is-dense" : "")}>
            {floors.map((floor) => {
              const here = all.filter((r) => r.floor === floor).sort(byNumber);
              return (
                <li key={floor} className="ws-floor">
                  <h3>
                    Level {floor}
                    <small>{here.filter((r) => r.status === "AVAILABLE").length} available</small>
                  </h3>
                  <span className="ws-pillar" aria-hidden="true">
                    <svg viewBox="0 0 26 13" fill="none" stroke="currentColor">
                      <path d="M1 1h24M3.500 1c0 3.500 2 5 4.500 5h10c2.500 0 4.500-1.500 4.500-5M6.500 6v2.500h13V6M5 11.500h16" />
                    </svg>
                  </span>
                  <ul className={wide ? "is-wide" : ""}>
                    {here.map((room) => (
                      <li key={room.roomId}>
                        <RoomTile
                          room={room}
                          wide={wide}
                          tip={tip}
                          note={occupantNote(room, data)}
                          dim={Boolean(only) && only !== room.status}
                        />
                      </li>
                    ))}
                  </ul>
                </li>
              );
            })}
          </ol>
          <div className="ws-legend" role="group" aria-label="Highlight rooms by status">
            {Object.entries(STATES).map(([key, { name, tone }]) => (
              <button
                key={key}
                type="button"
                className={"is-" + tone}
                aria-pressed={only === key}
                onClick={() => setOnly((v) => (v === key ? "" : key))}
              >
                <i aria-hidden="true" />
                {name} <b>{all.filter((r) => r.status === key).length}</b>
              </button>
            ))}
          </div>
          {roomsKnown && (
            <p className="ws-map-total">
              {occupied} of {plural(all.length, "room")} occupied
            </p>
          )}
        </>
      )}
      {bubble}
    </Panel>
  );
}
