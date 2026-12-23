import { useState } from "react";
import { BedDouble, ChevronDown, Plus, Wrench } from "lucide-react";
import { label } from "../../services/apiClient.js";
import { formatTime } from "../../utils/auditTime.js";
import { DataState } from "../workspace/Panel.jsx";
import { Facts } from "../frontdesk/parts.jsx";
import { PriorityChip, RoomPlaque, StateChip, StatusSummary, byUrgency, isOpen, matchesRoom, roomState, taskState } from "./parts.jsx";
import { PAGE, TaskActions } from "./TaskBoard.jsx";

/** A ledger line that opens to show its details and actions. */
export function LedgerEntry({ id, open, onToggle, lead, title, note, end, children }) {
  return (
    <li className={"rm-record" + (open ? " is-on" : "")}>
      <button type="button" data-pick={id} aria-expanded={open} aria-controls={"rm-d-" + id} onClick={onToggle}>
        {lead}
        <span className="rm-entry-text">
          <strong>{title}</strong>
          <span>{note}</span>
        </span>
        <span className="rm-record-end">{end}</span>
        <ChevronDown size={18} aria-hidden="true" />
      </button>
      {open && (
        <div className="rm-record-body" id={"rm-d-" + id}>
          {children}
        </div>
      )}
    </li>
  );
}

/** Arrow keys move between lines here without opening each one. */
export function moveWithArrows(e) {
  if (!["ArrowDown", "ArrowUp"].includes(e.key)) return;
  const items = [...e.currentTarget.querySelectorAll("[data-pick]")];
  const next = items[items.indexOf(document.activeElement) + (e.key === "ArrowDown" ? 1 : -1)];
  if (!items.includes(document.activeElement) || !next) return;
  e.preventDefault();
  next.focus();
}

export function RepairsLedger({ data, rooms, desk, find, setFind, onOpenRoom }) {
  const [state, setState] = useState("");
  const [picked, setPicked] = useState(null);
  const [limit, setLimit] = useState(PAGE);
  const all = data.rows || [];
  const count = (s) => (data.rows ? all.filter((t) => t.status === s).length : undefined);
  const roomOf = (number) => rooms.find((r) => r.roomNumber === number);
  const order = { IN_PROGRESS: 0, OPEN: 1, COMPLETED: 2 };
  const rows = all
    .filter((t) => (!state || t.status === state) && matchesRoom(t.room_number, find))
    .sort((a, b) => order[a.status] - order[b.status] || (isOpen(a) ? byUrgency(a, b) : b.id - a.id));
  // Rooms taken out of use without a repair written down would otherwise be missed here.
  const bare = data.rows && !state
    ? rooms.filter((r) => r.status === "MAINTENANCE" && matchesRoom(r.roomNumber, find) && !all.some((t) => isOpen(t) && t.room_number === r.roomNumber))
    : [];
  const toggle = (id) => setPicked((v) => (v === id ? null : id));

  return (
    <section className="rm-panel" aria-labelledby="rm-repairs">
      <header>
        <h2 id="rm-repairs">Room repairs and maintenance</h2>
        <button type="button" className="gx-btn gx-gold is-small" disabled={desk.busy} onClick={() => desk.ask({ type: "task", kind: "MAINTENANCE", room: null })}>
          <Plus size={16} aria-hidden="true" /> Add repair
        </button>
      </header>
      <StatusSummary
        name="Filter repairs"
        value={state}
        onChange={setState}
        partial={data.partial}
        items={[
          { key: "", title: "All", count: data.rows?.length },
          { key: "OPEN", title: "To start", count: count("OPEN"), tone: "warn" },
          { key: "IN_PROGRESS", title: "Under way", count: count("IN_PROGRESS"), tone: "info" },
          { key: "COMPLETED", title: "Finished", count: count("COMPLETED"), tone: "good" },
        ]}
      />
      {find && (
        <p className="rm-filtered">
          Only rooms matching “{find}”
          <button type="button" className="gx-link" onClick={() => setFind("")}>Show all rooms</button>
        </p>
      )}
      <DataState data={data} what="repairs" lines={4} />
      {data.rows && (
        <ul className="rm-ledger" onKeyDown={moveWithArrows}>
          {bare.map((room) => (
            <LedgerEntry
              key={"r" + room.roomId}
              id={"r" + room.roomId}
              open={picked === "r" + room.roomId}
              onToggle={() => toggle("r" + room.roomId)}
              lead={<RoomPlaque number={room.roomNumber} />}
              title="Out of use"
              note="No open repair is written down"
              end={<StateChip state={roomState(room.status)} />}
            >
              <div className="rm-actions">
                <button type="button" className="gx-btn gx-gold is-small" disabled={desk.busy} onClick={() => desk.ask({ type: "task", kind: "MAINTENANCE", room })}>
                  <Plus size={16} aria-hidden="true" /> Add repair
                </button>
                <button type="button" className="gx-btn gx-outline is-small" onClick={() => onOpenRoom(room)}>
                  <BedDouble size={16} aria-hidden="true" /> See room
                </button>
              </div>
            </LedgerEntry>
          ))}
          {rows.slice(0, limit).map((task) => {
            const room = roomOf(task.room_number);
            const id = "t" + task.id;
            return (
              <LedgerEntry
                key={id}
                id={id}
                open={picked === id}
                onToggle={() => toggle(id)}
                lead={<RoomPlaque number={task.room_number} />}
                title={task.description}
                note={task.assignee ? "Given to " + task.assignee : "Nobody assigned"}
                end={
                  <>
                    {isOpen(task) && <PriorityChip value={task.priority} />}
                    <StateChip state={taskState(task.status)} />
                  </>
                }
              >
                <Facts
                  className="rm-facts"
                  rows={[
                    ["Priority", label(task.priority)],
                    ["Added", formatTime(task.created_at)],
                    task.completed_at && ["Finished", formatTime(task.completed_at)],
                    room && ["Room", label(room.roomType)],
                    room && ["Room status", <StateChip key="s" state={roomState(room.status)} />],
                  ]}
                />
                <div className="rm-actions">
                  <TaskActions task={task} desk={desk} small />
                  {room && (
                    <button type="button" className="gx-btn gx-outline is-small" onClick={() => onOpenRoom(room)}>
                      <BedDouble size={16} aria-hidden="true" /> See room
                    </button>
                  )}
                </div>
              </LedgerEntry>
            );
          })}
        </ul>
      )}
      {rows.length > limit && (
        <button type="button" className="gx-btn gx-outline rm-more" onClick={() => setLimit((n) => n + PAGE)}>
          Show more ({rows.length - limit} left)
        </button>
      )}
      {data.rows && !rows.length && !bare.length && (
        <div className="rm-calm">
          <Wrench size={22} strokeWidth={1.5} aria-hidden="true" />
          <strong>{all.length ? "No repairs match" : "No repairs written down"}</strong>
        </div>
      )}
    </section>
  );
}
