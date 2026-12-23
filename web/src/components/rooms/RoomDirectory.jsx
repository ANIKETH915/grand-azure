import { label, money } from "../../services/apiClient.js";
import { SampleBadge } from "../staff/WorkspaceUI.jsx";
import { pickWithArrows } from "../frontdesk/parts.jsx";
import { RoomPlaque, StateChip, roomState, sleepsText } from "./parts.jsx";

/** The same rooms as the map, one line each, for reading down quickly. */
export function RoomDirectory({ groups, shownId, onPick }) {
  return (
    <div className="rm-directory" onKeyDown={pickWithArrows}>
      {groups.map(({ key, title, rooms }) => (
        <section key={key} aria-label={title}>
          <h3>{title}</h3>
          <ul>
            {rooms.map((room) => (
              <li key={room.roomId}>
                <button
                  type="button"
                  data-pick={room.roomId}
                  className={"rm-row" + (room.roomId === shownId ? " is-on" : "")}
                  aria-pressed={room.roomId === shownId}
                  onClick={() => onPick(room)}
                >
                  <RoomPlaque number={room.roomNumber} />
                  <strong>
                    {label(room.roomType)} <SampleBadge kind="rooms" id={room.roomId} />
                  </strong>
                  <span>{sleepsText(room.capacity)}</span>
                  <span>{money(room.price)}/night</span>
                  <StateChip state={roomState(room.status)} />
                </button>
              </li>
            ))}
          </ul>
        </section>
      ))}
    </div>
  );
}
