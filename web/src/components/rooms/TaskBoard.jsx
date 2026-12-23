import { useEffect, useState } from "react";
import { BedDouble, Check, CircleCheckBig, Play, Plus, Search, Sparkles, UserRoundPen } from "lucide-react";
import { label } from "../../services/apiClient.js";
import { formatTime } from "../../utils/auditTime.js";
import { DataState } from "../workspace/Panel.jsx";
import { DetailPane, Facts, pickWithArrows } from "../frontdesk/parts.jsx";
import { PriorityChip, RoomPlaque, RoomSign, StateChip, StatusSummary, byUrgency, matchesRoom, roomState, sleepsText, taskState, useDrawer } from "./parts.jsx";

export const PAGE = 40;

/** What may be done with a task now: start it, hand it over, or finish it. The server allows no other step. */
export function TaskActions({ task, desk, small = false }) {
  const { busy, updateTask, ask } = desk;
  if (task.status === "COMPLETED") return null;
  const size = small ? " is-small" : "";
  return task.status === "OPEN" ? (
    <button type="button" className={"gx-btn gx-gold" + size} disabled={busy} onClick={() => ask({ type: "assign", task })}>
      <Play size={16} aria-hidden="true" /> Start
    </button>
  ) : (
    <>
      <button type="button" className={"gx-btn gx-gold" + size} disabled={busy} onClick={() => updateTask(task, "COMPLETED", task.assignee)}>
        <Check size={17} aria-hidden="true" /> Mark finished
      </button>
      <button type="button" className={"gx-btn gx-outline" + size} disabled={busy} onClick={() => ask({ type: "assign", task })}>
        <UserRoundPen size={16} aria-hidden="true" /> Change person
      </button>
    </>
  );
}

const whenText = (task) => (task.completed_at ? "Finished " + formatTime(task.completed_at) : "Added " + formatTime(task.created_at));

function ServiceDocument({ entry, desk, onOpenRoom }) {
  const { task, room } = entry;
  const canClean = room?.status === "CLEANING" && entry.kind === "HOUSEKEEPING";
  const ready = canClean && (
    <button type="button" className={"gx-btn " + (task ? "gx-outline" : "gx-gold")} disabled={desk.busy} onClick={() => desk.ask({ type: "ready", room })}>
      <Sparkles size={16} aria-hidden="true" /> Mark room clean
    </button>
  );
  return (
    <article className="rm-doc">
      <RoomSign title={"Room " + entry.number} note={room && label(room.roomType)} />
      {task && <p className="rm-doc-task">{task.description}</p>}
      <Facts
        className="rm-facts"
        rows={[
          task && ["Task", <StateChip key="t" state={taskState(task.status)} />],
          task && ["Priority", label(task.priority)],
          task && ["Given to", task.assignee || "Nobody yet"],
          task && ["Added", formatTime(task.created_at)],
          task?.completed_at && ["Finished", formatTime(task.completed_at)],
          room && ["Room status", <StateChip key="r" state={roomState(room.status)} />],
          room && ["Capacity", sleepsText(room.capacity)],
        ].filter(Boolean)}
      />
      {!task && <p className="rm-note">This room is waiting to be cleaned, but nobody has added a task for it.</p>}
      <div className="rm-actions">
        {task && <TaskActions task={task} desk={desk} />}
        {ready}
        {!task && (
          <button type="button" className="gx-btn gx-outline" disabled={desk.busy} onClick={() => desk.ask({ type: "task", kind: "HOUSEKEEPING", room })}>
            <Plus size={17} aria-hidden="true" /> Add a task
          </button>
        )}
        {room && (
          <button type="button" className="gx-btn gx-outline" onClick={() => onOpenRoom(room)}>
            <BedDouble size={16} aria-hidden="true" /> See room
          </button>
        )}
      </div>
    </article>
  );
}

/** Cleaning tasks or guest requests, grouped by how far each has got. */
export function TaskBoard({ kind, data, rooms, desk, find, setFind, onOpenRoom, children }) {
  const [state, setState] = useState("");
  const [picked, setPicked] = useState(null);
  const [limit, setLimit] = useState(PAGE);
  const drawer = useDrawer();
  const cleaning = kind === "HOUSEKEEPING";
  const roomOf = (number) => rooms.find((r) => r.roomNumber === number);

  useEffect(() => setLimit(PAGE), [state, find]);

  const all = (data.rows || []).map((task) => ({ id: "t" + task.id, kind, number: task.room_number, room: roomOf(task.room_number), task }));
  const waiting = cleaning ? rooms.filter((r) => r.status === "CLEANING") : [];
  const has = (number) => all.some((e) => e.number === number && e.task.status !== "COMPLETED");
  const bare = waiting.filter((r) => !has(r.roomNumber)).map((room) => ({ id: "r" + room.roomId, kind, number: room.roomNumber, room }));
  const count = (s) => (data.rows ? all.filter((e) => e.task.status === s).length : undefined);

  const inState = (s) => all.filter((e) => e.task.status === s && (!state || state === s || (state === "ROOMS" && s !== "COMPLETED" && e.room?.status === "CLEANING")));
  const urgent = (list) => [...list].sort((a, b) => byUrgency(a.task, b.task));
  const groups = data.rows
    ? [
        ["Under way", urgent(inState("IN_PROGRESS"))],
        ["To start", urgent(inState("OPEN"))],
        ["Waiting, no task yet", !state || state === "ROOMS" ? bare : []],
        ["Finished", inState("COMPLETED")],
      ]
        .map(([title, entries]) => [title, entries.filter((e) => matchesRoom(e.number, find))])
        .filter(([, entries]) => entries.length)
    : [];

  // Finished work can be years long; it opens a part at a time.
  let left = limit;
  const shownGroups = groups.map(([title, entries]) => {
    const part = entries.slice(0, Math.max(0, left));
    left -= part.length;
    return [title, part, entries.length];
  });
  const total = groups.reduce((n, [, entries]) => n + entries.length, 0);
  const visible = shownGroups.flatMap(([, part]) => part);
  const shown = visible.find((e) => e.id === picked) || visible[0];
  const quiet = data.rows && !bare.length && !all.some((e) => e.task.status !== "COMPLETED");

  return (
    <>
      <StatusSummary
        name={cleaning ? "Filter cleaning tasks" : "Filter guest requests"}
        value={state}
        onChange={setState}
        partial={data.partial}
        items={[
          { key: "", title: "All tasks", count: data.rows?.length },
          { key: "OPEN", title: "To start", count: count("OPEN"), tone: "warn" },
          { key: "IN_PROGRESS", title: "Under way", count: count("IN_PROGRESS"), tone: "info" },
          { key: "COMPLETED", title: "Finished", count: count("COMPLETED"), tone: "good" },
          ...(cleaning ? [{ key: "ROOMS", title: "Rooms being cleaned", count: waiting.length, tone: "plain" }] : []),
        ]}
      />
      <div className="fd-tools">
        <div className="fd-filters">
          <label className="fd-filter is-wide">
            <Search size={17} aria-hidden="true" />
            <input type="search" value={find} onChange={(e) => setFind(e.target.value)} placeholder="Room number" aria-label="Find a room" />
          </label>
          {children}
        </div>
        <button type="button" className="gx-btn gx-gold" disabled={desk.busy} onClick={() => desk.ask({ type: "task", kind, room: null })}>
          <Plus size={17} aria-hidden="true" /> {cleaning ? "Add cleaning task" : "Add request"}
        </button>
      </div>
      <DataState data={data} what="tasks" lines={5} />
      {data.rows && (
        <div className="fd-split rm-split">
          <div className="rm-flow" onKeyDown={pickWithArrows}>
            {shownGroups.map(
              ([title, part, size]) =>
                part.length > 0 && (
                  <section key={title}>
                    <h3>
                      {title} <small>{size}</small>
                    </h3>
                    <ul>
                      {part.map((e) => (
                        <li key={e.id} className={"is-" + (e.task ? taskState(e.task.status).tone : "plain") + (e.id === shown?.id ? " is-on" : "")}>
                          <button
                            type="button"
                            data-pick={e.id}
                            className="rm-task"
                            aria-pressed={e.id === shown?.id}
                            onClick={() => {
                              setPicked(e.id);
                              drawer.show();
                            }}
                          >
                            <RoomPlaque number={e.number} />
                            <span className="rm-entry-text">
                              <strong>{e.task ? e.task.description : "Waiting to be cleaned"}</strong>
                              <span>{e.task ? (e.task.assignee ? "Given to " + e.task.assignee : "Nobody assigned") : "No task added"}</span>
                            </span>
                            <span className="rm-task-end">
                              {e.task && e.task.status !== "COMPLETED" && <PriorityChip value={e.task.priority} />}
                              {e.task && <small>{whenText(e.task)}</small>}
                            </span>
                          </button>
                        </li>
                      ))}
                    </ul>
                  </section>
                )
            )}
            {total > limit && (
              <button type="button" className="gx-btn gx-outline rm-more" onClick={() => setLimit((n) => n + PAGE)}>
                Show more ({total - limit} left)
              </button>
            )}
            {quiet && !state && !find.trim() ? (
              <div className="rm-calm">
                <CircleCheckBig size={24} strokeWidth={1.5} aria-hidden="true" />
                <strong>{cleaning ? "Nothing to clean right now" : "No open guest requests"}</strong>
                <span>{cleaning ? "A cleaning task is added by itself when a guest checks out." : "Add one when a guest asks for something."}</span>
              </div>
            ) : (
              !total && (
                <div className="rm-calm">
                  <strong>No tasks match</strong>
                  <button type="button" className="gx-link" onClick={() => { setState(""); setFind(""); }}>
                    Clear filters
                  </button>
                </div>
              )
            )}
          </div>
          {shown && (
            <DetailPane open={drawer.open} name={"Room " + shown.number} stamp={shown.id} onClose={drawer.close}>
              <ServiceDocument entry={shown} desk={desk} onOpenRoom={onOpenRoom} />
            </DetailPane>
          )}
        </div>
      )}
    </>
  );
}
