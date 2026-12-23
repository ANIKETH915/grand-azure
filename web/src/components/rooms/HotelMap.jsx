import { UsersRound } from "lucide-react";
import { label, money } from "../../services/apiClient.js";
import { SampleBadge } from "../staff/WorkspaceUI.jsx";
import { pickWithArrows } from "../frontdesk/parts.jsx";
import { RoomDoor, RoomPlaque, StateChip, roomState, sleepsText } from "./parts.jsx";

function Column() {
  const cap = "M1 1h26M3 4h22M4 4c0 5 2 6.500 5 6.500h10c3 0 5-1.500 5-6.500M7 13.500h14";
  return (
    <span className="rm-column" aria-hidden="true">
      <svg viewBox="0 0 28 15" fill="none" stroke="currentColor"><path d={cap} /></svg>
      <svg viewBox="0 0 28 15" fill="none" stroke="currentColor"><path d={cap} /></svg>
    </span>
  );
}

function MapEntry({ room, on, onPick, size }) {
  const state = roomState(room.status);
  const type = label(room.roomType);
  const facts = `${sleepsText(room.capacity)}, ${money(room.price)} a night`;
  if (size === "tile") {
    return (
      <button
        type="button"
        data-pick={room.roomId}
        className={`rm-tile is-${state.tone}${on ? " is-on" : ""}`}
        aria-pressed={on}
        aria-label={`Room ${room.roomNumber}, ${state.name}. ${type}, ${facts}`}
        title={`${type}, ${facts}`}
        onClick={() => onPick(room)}
      >
        <RoomDoor on={on} />
        <RoomPlaque number={room.roomNumber} />
        <small>
          <i className={"rm-dot is-" + state.tone} aria-hidden="true" />
          {state.name}
        </small>
      </button>
    );
  }
  return (
    <button type="button" data-pick={room.roomId} className={"rm-entry" + (on ? " is-on" : "")} aria-pressed={on} onClick={() => onPick(room)}>
      <RoomDoor on={on} />
      <RoomPlaque number={room.roomNumber} />
      <span className="rm-entry-text">
        <strong>
          {type} <SampleBadge kind="rooms" id={room.roomId} />
        </strong>
        <span className="rm-meta">
          <span>
            <UsersRound size={14} aria-hidden="true" /> {sleepsText(room.capacity)}
          </span>
          <span>{money(room.price)}/night</span>
        </span>
      </span>
      <StateChip state={state} />
    </button>
  );
}

/** The hotel from the front: a storey between columns for every floor it really has. */
export function HotelMap({ groups, byFloor, shownId, onPick }) {
  return (
    <div className={"rm-building" + (byFloor ? "" : " is-types")} onKeyDown={pickWithArrows}>
      <span className="rm-cornice" aria-hidden="true" />
      {groups.map(({ key, title, number, rooms }) => {
        const size = rooms.length > 8 ? "tile" : rooms.length > 2 ? "card" : "wide";
        return (
          <section key={key} className="rm-floor" aria-label={title}>
            <h3>
              {number !== undefined ? (
                <>
                  <small>Floor</small> {number}
                </>
              ) : (
                title
              )}
            </h3>
            <Column />
            <ul className={"is-" + size}>
              {rooms.map((room) => (
                <li key={room.roomId}>
                  <MapEntry room={room} size={size} on={room.roomId === shownId} onPick={onPick} />
                </li>
              ))}
            </ul>
            <Column />
          </section>
        );
      })}
      <span className="rm-plinth" aria-hidden="true" />
    </div>
  );
}
