import { useEffect, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { motion } from "motion/react";
import { Building2, List, Plus, RefreshCw, Search } from "lucide-react";
import { label, newUuid } from "../../services/apiClient.js";
import { useKeptRows } from "../../hooks/useHotelRooms.js";
import { useSession } from "../../context/SessionContext.jsx";
import { useMutation } from "../../hooks/useMutation.js";
import { roomStates, types } from "../staff/workspaceConstants.js";
import { Feedback } from "../staff/WorkspaceUI.jsx";
import { DataState } from "../workspace/Panel.jsx";
import { DetailPane, Empty, pickWithArrows } from "../frontdesk/parts.jsx";
import { HotelMap } from "./HotelMap.jsx";
import { RepairsLedger } from "./RepairsLedger.jsx";
import { RoomDialogs } from "./RoomDialogs.jsx";
import { RoomDirectory } from "./RoomDirectory.jsx";
import { RoomDocument } from "./RoomDocument.jsx";
import { SuppliesDirectory, signed } from "./SuppliesDirectory.jsx";
import { TaskBoard } from "./TaskBoard.jsx";
import { StatusSummary, byText, isOpen, matchesRoom, roomState, useDrawer } from "./parts.jsx";

const TABS = [
  ["rooms", "All rooms"],
  ["housekeeping", "Housekeeping"],
  ["repairs", "Repairs and supplies"],
];
const pathOf = (tab) => "/staff/rooms" + (tab === "rooms" ? "" : "?view=" + tab);

/** Storeys from the top down, or room types in the hotel's own order. */
function grouped(rooms, byFloor) {
  const groups = new Map();
  for (const room of rooms) {
    const key = byFloor ? (room.floor ?? "none") : room.roomType;
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push(room);
  }
  const rank = (key) => (types.includes(key) ? types.indexOf(key) : types.length);
  return [...groups]
    .sort(([a], [b]) => (byFloor ? (a === "none") - (b === "none") || b - a : rank(a) - rank(b)))
    .map(([key, list]) => ({
      key,
      title: !byFloor ? label(key) : key === "none" ? "No floor given" : "Floor " + key,
      number: byFloor && key !== "none" ? key : undefined,
      rooms: list.sort((a, b) => byText(a.roomNumber, b.roomNumber)),
    }));
}

function AllRooms({ rooms, tasks, repairs, stamp, desk, view, filters, setFilters, picked, setPicked, drawer, onOpenTasks }) {
  const { query, type, by, status } = filters;
  const set = (part) => setFilters((old) => ({ ...old, ...part }));
  const all = rooms.rows || [];
  const byFloor = by === "floor";
  const groups = grouped(all.filter((r) => (!type || r.roomType === type) && (!status || r.status === status) && matchesRoom(r.roomNumber, query)), byFloor);
  const visible = groups.flatMap((g) => g.rooms);
  // The paper always belongs to a room that is on screen and marked.
  const shown = visible.find((r) => r.roomId === picked) || visible[0];
  const count = (s) => (rooms.rows ? all.filter((r) => !s || r.status === s).length : undefined);
  const pick = (room) => {
    setPicked(room.roomId);
    drawer.show();
  };

  return (
    <>
      <StatusSummary
        name="Filter rooms by status"
        value={status}
        onChange={(s) => set({ status: s })}
        partial={rooms.partial}
        items={[{ key: "", title: "All rooms", count: count("") }, ...roomStates.map((s) => ({ key: s, title: roomState(s).name, count: count(s), tone: roomState(s).tone }))]}
      />
      <div className="fd-tools">
        <div className="fd-filters">
          <label className="fd-filter is-wide">
            <Search size={17} aria-hidden="true" />
            <input type="search" value={query} onChange={(e) => set({ query: e.target.value })} placeholder="Room number" aria-label="Find a room" />
          </label>
          <label className="fd-filter">
            <span>Type</span>
            <select value={type} onChange={(e) => set({ type: e.target.value })}>
              <option value="">Any</option>
              {types.map((t) => (
                <option key={t} value={t}>
                  {label(t)}
                </option>
              ))}
            </select>
          </label>
          <label className="fd-filter">
            <span>Group by</span>
            <select value={by} onChange={(e) => set({ by: e.target.value })}>
              <option value="floor">Floor</option>
              <option value="type">Type</option>
            </select>
          </label>
          <label className="fd-filter rm-by-status">
            <span>Status</span>
            <select value={status} onChange={(e) => set({ status: e.target.value })}>
              <option value="">All</option>
              {roomStates.map((s) => (
                <option key={s} value={s}>
                  {roomState(s).name}
                </option>
              ))}
            </select>
          </label>
        </div>
      </div>
      <DataState data={rooms} what="rooms" lines={6} />
      {rooms.rows && !shown && (
        <Empty icon={Building2} title={all.length ? "No rooms match these filters." : desk.admin ? "No rooms yet. Use Add room to add the first one." : "No rooms yet. Your administrator adds them."}>
          {all.length > 0 && (
            <button type="button" className="gx-btn gx-outline" onClick={() => set({ query: "", type: "", status: "" })}>
              Clear filters
            </button>
          )}
        </Empty>
      )}
      {shown && (
        <div className="fd-split rm-split">
          {view === "map" ? (
            <HotelMap groups={groups} byFloor={byFloor} shownId={shown.roomId} onPick={pick} />
          ) : (
            <RoomDirectory groups={groups} shownId={shown.roomId} onPick={pick} />
          )}
          <DetailPane open={drawer.open} name={"Room " + shown.roomNumber} stamp={shown.roomId} onClose={drawer.close}>
            <RoomDocument
              room={shown}
              tasks={tasks.rows}
              repairs={repairs.rows}
              stamp={stamp}
              busy={desk.busy}
              framed={view === "list"}
              onReady={(room) => desk.ask({ type: "ready", room })}
              onAddTask={(room) => desk.ask({ type: "task", kind: room.status === "MAINTENANCE" ? "MAINTENANCE" : "HOUSEKEEPING", anyKind: true, room })}
              onOpenTasks={onOpenTasks}
              manage={desk.admin ? desk.ask : undefined}
            />
          </DetailPane>
        </div>
      )}
    </>
  );
}

/** The rooms page: the hotel itself, its cleaning, and its repairs and supplies. Administrators also change the rooms and items. */
export function RoomsWorkspace({ initialTab }) {
  const admin = useSession().account.role === "ADMIN";
  const location = useLocation();
  const navigate = useNavigate();
  const wanted = new URLSearchParams(location.search).get("view");
  const tab = TABS.some(([id]) => id === wanted) ? wanted : initialTab;

  const [view, setView] = useState("map");
  const [filters, setFilters] = useState({ query: "", type: "", by: "floor", status: "" });
  const [picked, setPicked] = useState(null);
  const [find, setFind] = useState("");
  const [kind, setKind] = useState("HOUSEKEEPING");
  const [supplies, setSupplies] = useState("items");
  const [ask, setAsk] = useState(null);
  const [done, setDone] = useState("");
  const [stamp, setStamp] = useState(0);
  const drawer = useDrawer();
  const tabs = useRef(null);
  const m = useMutation();

  const rooms = useKeptRows("/rooms");
  const cleaning = useKeptRows("/operations/tasks?kind=HOUSEKEEPING");
  const repairs = useKeptRows("/operations/tasks?kind=MAINTENANCE");
  const requests = useKeptRows("/operations/tasks?kind=GUEST_REQUEST", tab === "housekeeping" && kind === "GUEST_REQUEST");
  const stock = useKeptRows("/operations/inventory", tab === "repairs");
  const moves = useKeptRows("/operations/movements", tab === "repairs" && supplies === "history");
  const sources = [rooms, cleaning, repairs, requests, stock, moves];
  const refreshing = sources.some((s) => s.busy);

  const refresh = () => {
    sources.forEach((s) => s.reload());
    setStamp((n) => n + 1);
  };

  // What was said about the last change belongs to the view it was made in.
  useEffect(() => {
    setDone("");
    m.clear();
    drawer.close();
    // On a phone the tabs scroll sideways; keep the open one in sight.
    const on = tabs.current.querySelector("[aria-selected='true']");
    tabs.current.scrollLeft = on.offsetLeft - 40;
  }, [tab]);

  // Other pages open a room here by its number.
  const wantedRoom = location.state?.room;
  const answered = useRef(null);
  useEffect(() => {
    if (!wantedRoom || !rooms.rows || answered.current === location.key) return;
    answered.current = location.key;
    const room = rooms.rows.find((r) => r.roomNumber === String(wantedRoom));
    if (!room) return setFilters({ query: String(wantedRoom), type: "", by: "floor", status: "" });
    setFilters((old) => ({ ...old, query: "", type: "", status: "" }));
    setPicked(room.roomId);
    drawer.show();
    requestAnimationFrame(() => document.querySelector(`.rm [data-pick="${room.roomId}"]`)?.scrollIntoView({ block: "center" }));
  }, [wantedRoom, rooms.rows, location.key]);

  function openTab(id) {
    if (id !== tab) navigate(pathOf(id));
  }

  async function act(path, method, body, text) {
    setDone("");
    let saved = false;
    await m.run(path, { method, body }, () => {
      saved = true;
    });
    if (saved) {
      setAsk(null);
      setDone(text);
    }
    // After a refusal the page may be out of date, so it is read again either way.
    refresh();
    return saved;
  }

  const desk = {
    admin,
    busy: m.busy,
    error: m.error,
    ask: (next) => {
      m.clear();
      setDone("");
      setAsk(next);
    },
    close: () => {
      m.clear();
      setAsk(null);
    },
    createTask: async (room, task) => {
      const saved = await act("/operations/task-create", "POST", { roomId: String(room.roomId), ...task, requestId: newUuid() }, `Added for room ${room.roomNumber}: ${task.description}`);
      // Never leave the new task hidden behind the room being looked up.
      if (saved && !matchesRoom(room.roomNumber, find)) setFind("");
    },
    updateTask: (task, status, assignee) =>
      act(
        "/operations/task-update",
        "POST",
        { id: String(task.id), status, assignee: assignee || "", requestId: newUuid() },
        `Room ${task.room_number}: ${status === "COMPLETED" ? "the task is finished." : task.status === "OPEN" ? "the task has started." : "the person is changed."}`
      ),
    moveStock: (item, delta, reason, requestId) =>
      act("/operations/stock", "POST", { itemId: String(item.id), delta: String(delta), reason, requestId }, `${item.name}: ${signed(delta)} ${item.unit}`),
    saveRoom: (room, body) =>
      act(room ? "/rooms/" + room.roomId : "/rooms", room ? "PUT" : "POST", body, room ? `Room ${body.roomNumber} is changed.` : `Room ${body.roomNumber} is added.`),
    holdRoom: async (room) => {
      const saved = await act("/operations/room-hold", "POST", { roomId: String(room.roomId), requestId: newUuid() }, `Room ${room.roomNumber} is out of use.`);
      if (!saved) setAsk(null);
    },
    releaseRoom: (room, status) =>
      status === "CLEANING"
        ? act("/operations/room-release", "POST", { roomId: String(room.roomId), requestId: newUuid() }, `Room ${room.roomNumber} goes to housekeeping.`)
        : act(`/rooms/${room.roomId}/status`, "PUT", { status }, `Room ${room.roomNumber} is free again.`),
    saveItem: (item, body, requestId) =>
      act("/operations/inventory-save", "POST", { ...(item && { id: String(item.id) }), ...body, requestId }, item ? `${body.name} is changed.` : `${body.name} is added. Its stock starts at zero.`),
    markClean: async (room) => {
      const saved = await act(`/rooms/${room.roomId}/status`, "PUT", { status: "AVAILABLE" }, `Room ${room.roomNumber} is clean and free.`);
      if (!saved) setAsk(null);
    },
  };

  function openRoom(room) {
    navigate("/staff/rooms", { state: { room: room.roomNumber } });
  }
  function openTasks(to, room) {
    setFind(room.roomNumber);
    if (to === "housekeeping") setKind("HOUSEKEEPING");
    openTab(to);
  }

  const counts = {
    rooms: rooms.rows && !rooms.partial ? rooms.rows.length : null,
    housekeeping: cleaning.rows && !cleaning.partial ? cleaning.rows.filter(isOpen).length : null,
    repairs: repairs.rows && !repairs.partial ? repairs.rows.filter(isOpen).length : null,
  };
  const list = rooms.rows || [];

  return (
    <div className="fd rm">
      <h1>Rooms</h1>
      <div className="fd-bar">
        <div ref={tabs} className="fd-tabs" role="tablist" aria-label="Rooms views" onKeyDown={pickWithArrows}>
          {TABS.map(([id, name]) => (
            <button key={id} type="button" role="tab" id={"rm-tab-" + id} data-pick={id} aria-selected={tab === id} aria-controls="rm-view" onClick={() => {
              // A room looked up from its paper stays looked up only on the way there.
              if (id !== tab) setFind("");
              openTab(id);
            }}>
              {name}
              {counts[id] !== null && (
                <span>
                  {counts[id]}
                  {id !== "rooms" && <em className="sr-only"> open</em>}
                </span>
              )}
              {tab === id && <motion.i layoutId="rm-tab-line" transition={{ duration: 0.22 }} aria-hidden="true" />}
            </button>
          ))}
        </div>
        <div className="fd-bar-end">
          {tab === "rooms" && (
            <div className="fd-toggle" role="group" aria-label="Display mode">
              <button type="button" aria-pressed={view === "map"} onClick={() => setView("map")}>
                <Building2 size={16} aria-hidden="true" /> Cards
              </button>
              <button type="button" aria-pressed={view === "list"} onClick={() => setView("list")}>
                <List size={16} aria-hidden="true" /> List
              </button>
            </div>
          )}
          {tab === "housekeeping" && (
            <div className="fd-toggle" role="group" aria-label="Kind of task">
              <button type="button" aria-pressed={kind === "HOUSEKEEPING"} onClick={() => setKind("HOUSEKEEPING")}>
                Cleaning
              </button>
              <button type="button" aria-pressed={kind === "GUEST_REQUEST"} onClick={() => setKind("GUEST_REQUEST")}>
                Guest requests
              </button>
            </div>
          )}
          {admin && tab === "rooms" && (
            <button type="button" className="gx-btn gx-outline is-small" onClick={() => desk.ask({ type: "room" })}>
              <Plus size={16} aria-hidden="true" /> Add room
            </button>
          )}
          <button type="button" className="gx-link fd-refresh" disabled={refreshing} onClick={refresh}>
            <RefreshCw size={16} aria-hidden="true" className={refreshing ? "is-turning" : undefined} /> Refresh
          </button>
        </div>
      </div>

      {(!ask || ["ready", "hold"].includes(ask.type)) && <Feedback m={{ error: m.error, message: done }} />}

      <motion.div key={tab} id="rm-view" role="tabpanel" aria-labelledby={"rm-tab-" + tab} initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ duration: 0.18 }}>
        {tab === "rooms" && (
          <AllRooms
            rooms={rooms}
            tasks={cleaning}
            repairs={repairs}
            stamp={stamp}
            desk={desk}
            view={view}
            filters={filters}
            setFilters={setFilters}
            picked={picked}
            setPicked={setPicked}
            drawer={drawer}
            onOpenTasks={openTasks}
          />
        )}
        {tab === "housekeeping" && (
          <TaskBoard
            key={kind}
            kind={kind}
            data={kind === "HOUSEKEEPING" ? cleaning : requests}
            rooms={list}
            desk={desk}
            find={find}
            setFind={setFind}
            onOpenRoom={openRoom}
          />
        )}
        {tab === "repairs" && (
          <div className="rm-pair">
            <RepairsLedger data={repairs} rooms={list} desk={desk} find={find} setFind={setFind} onOpenRoom={openRoom} />
            <SuppliesDirectory stock={stock} history={moves} tab={supplies} setTab={setSupplies} desk={desk} />
          </div>
        )}
      </motion.div>

      <RoomDialogs ask={ask} rooms={list} desk={desk} />
    </div>
  );
}
