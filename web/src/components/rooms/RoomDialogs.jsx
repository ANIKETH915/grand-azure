import { useState } from "react";
import { label, newUuid } from "../../services/apiClient.js";
import { types } from "../staff/workspaceConstants.js";
import { Dialog } from "../ui/Dialog.jsx";
import { ConfirmDialog, Feedback, Field } from "../staff/WorkspaceUI.jsx";
import { TASK_KINDS, byText } from "./parts.jsx";

const nice = (n) => Number(n).toLocaleString("en-IN");
const trimmed = (f, key) => String(f.get(key) || "").trim();

function TaskForm({ ask, rooms, desk }) {
  const [kind, setKind] = useState(ask.kind);
  const fixedKind = !ask.anyKind;
  const title = !fixedKind ? "Add a task" : { HOUSEKEEPING: "Add cleaning task", MAINTENANCE: "Add repair", GUEST_REQUEST: "Add guest request" }[kind];
  return (
    <Dialog variant="sheet" title={title} note={ask.room ? "Room " + ask.room.roomNumber : undefined} busy={desk.busy} onClose={desk.close}>
      <form
        onSubmit={(e) => {
          e.preventDefault();
          const f = new FormData(e.currentTarget);
          const room = ask.room || rooms.find((r) => String(r.roomId) === f.get("roomId"));
          desk.createTask(room, { kind, description: trimmed(f, "description"), priority: f.get("priority"), assignee: trimmed(f, "assignee") });
        }}
      >
        <Feedback m={{ error: desk.error }} />
        {!ask.room && (
          <Field title="Room">
            <select name="roomId" required defaultValue="">
              <option value="">Choose…</option>
              {[...rooms].sort((a, b) => byText(a.roomNumber, b.roomNumber)).map((r) => (
                <option key={r.roomId} value={r.roomId}>
                  {r.roomNumber}
                </option>
              ))}
            </select>
          </Field>
        )}
        {!fixedKind && (
          <Field title="Kind of work">
            <select value={kind} onChange={(e) => setKind(e.target.value)}>
              {Object.entries(TASK_KINDS).map(([key, name]) => (
                <option key={key} value={key}>
                  {name}
                </option>
              ))}
            </select>
          </Field>
        )}
        <Field title="What needs doing?">
          <input name="description" required maxLength={240} pattern=".*\S.*" title="Say what needs doing" />
        </Field>
        <Field title="Priority">
          <select name="priority" defaultValue="NORMAL">
            <option value="NORMAL">Normal</option>
            <option value="HIGH">High</option>
            <option value="URGENT">Urgent</option>
          </select>
        </Field>
        <Field title="Give to (name, optional)">
          <input name="assignee" maxLength={120} />
        </Field>
        {kind === "MAINTENANCE" && (
          <p className="rm-note">The room can still be booked. {desk.admin ? "To stop bookings, take it out of use on its own page." : "Only an administrator can take it out of use."}</p>
        )}
        <div className="ga-actions">
          <button className="gx-btn gx-gold" disabled={desk.busy}>
            {desk.busy ? "Saving…" : "Add"}
          </button>
          <button type="button" className="gx-btn gx-outline" disabled={desk.busy} onClick={desk.close}>
            Cancel
          </button>
        </div>
      </form>
    </Dialog>
  );
}

function AssignForm({ task, desk }) {
  const starting = task.status === "OPEN";
  return (
    <Dialog title={starting ? "Start this task" : "Change person"} note={`Room ${task.room_number}, ${task.description}`} busy={desk.busy} onClose={desk.close}>
      <form
        onSubmit={(e) => {
          e.preventDefault();
          desk.updateTask(task, "IN_PROGRESS", trimmed(new FormData(e.currentTarget), "assignee"));
        }}
      >
        <Feedback m={{ error: desk.error }} />
        <Field title="Give to (name, optional)">
          <input name="assignee" defaultValue={task.assignee || ""} maxLength={120} />
        </Field>
        <div className="ga-actions">
          <button className="gx-btn gx-gold" disabled={desk.busy}>
            {desk.busy ? "Saving…" : starting ? "Start" : "Save"}
          </button>
          <button type="button" className="gx-btn gx-outline" disabled={desk.busy} onClick={desk.close}>
            Cancel
          </button>
        </div>
      </form>
    </Dialog>
  );
}

function StockForm({ item, desk }) {
  // One number for this form, so sending it twice can never count the stock twice.
  const [requestId] = useState(newUuid);
  const [remove, setRemove] = useState(false);
  const [count, setCount] = useState("");
  const [reason, setReason] = useState("");
  const [checking, setChecking] = useState(false);
  const n = Number(count);
  const next = Number(item.stock) + (remove ? -n : n);
  const short = remove && n > Number(item.stock);
  return (
    <>
      <Dialog title="Add or remove stock" note={`${item.name}, ${nice(item.stock)} ${item.unit} now`} busy={desk.busy} onClose={desk.close}>
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (!short) setChecking(true);
          }}
        >
          <Feedback m={{ error: checking ? "" : desk.error }} />
          <div className="rm-choice" role="radiogroup" aria-label="Add or remove">
            {[[false, "Add"], [true, "Remove"]].map(([value, name]) => (
              <label key={name}>
                <input type="radio" name="way" checked={remove === value} onChange={() => setRemove(value)} />
                {name}
              </label>
            ))}
          </div>
          <Field title={`How many? (${item.unit})`}>
            <input type="number" inputMode="numeric" min="1" max="1000000" step="1" required value={count} onChange={(e) => setCount(e.target.value)} />
          </Field>
          {short && <p className="rm-note is-bad" role="alert">Only {nice(item.stock)} {item.unit} are in store.</p>}
          <Field title="Reason">
            <input required maxLength={240} pattern=".*\S.*" title="Say why the stock changed" value={reason} onChange={(e) => setReason(e.target.value)} />
          </Field>
          <div className="ga-actions">
            <button className="gx-btn gx-gold" disabled={desk.busy || short}>
              Continue
            </button>
            <button type="button" className="gx-btn gx-outline" disabled={desk.busy} onClick={desk.close}>
              Cancel
            </button>
          </div>
        </form>
      </Dialog>
      <ConfirmDialog
        dialog={
          checking && {
            title: remove ? "Remove this stock?" : "Add this stock?",
            message: `${item.name} goes from ${nice(item.stock)} to ${nice(next)} ${item.unit}. The stock count changes straight away.`,
            confirmLabel: remove ? "Remove stock" : "Add stock",
          }
        }
        busy={desk.busy}
        onCancel={() => setChecking(false)}
        onConfirm={() => desk.moveStock(item, remove ? -n : n, reason.trim(), requestId).then(() => setChecking(false))}
      />
    </>
  );
}

/** Administrators only: a new room, or a change to one. */
function RoomForm({ room, desk }) {
  return (
    <Dialog variant="sheet" title={room ? "Edit room " + room.roomNumber : "Add a room"} busy={desk.busy} onClose={desk.close}>
      <form
        onSubmit={(e) => {
          e.preventDefault();
          const f = new FormData(e.currentTarget);
          desk.saveRoom(room, {
            roomNumber: trimmed(f, "number"),
            roomType: f.get("type"),
            floor: Number(f.get("floor")),
            price: Number(f.get("price")),
            capacity: Number(f.get("capacity")),
          });
        }}
      >
        <Feedback m={{ error: desk.error }} />
        <Field title="Room number">
          <input name="number" defaultValue={room?.roomNumber || ""} required maxLength={20} pattern=".*\S.*" title="Enter the room number" />
        </Field>
        <Field title="Type">
          <select name="type" defaultValue={room?.roomType || "STANDARD"}>
            {types.map((t) => (
              <option key={t} value={t}>
                {label(t)}
              </option>
            ))}
          </select>
        </Field>
        <Field title="Floor">
          <input name="floor" type="number" inputMode="numeric" min="0" max="200" defaultValue={room?.floor ?? 1} required />
        </Field>
        <Field title="Price per night (₹)">
          <input name="price" type="number" inputMode="decimal" min="0.01" max="9999999999.99" step="0.01" defaultValue={room?.price || ""} required />
        </Field>
        <Field title="Sleeps">
          <input name="capacity" type="number" inputMode="numeric" min="1" max="20" defaultValue={room?.capacity ?? 2} required />
        </Field>
        {room && <p className="rm-note">A new price is for new bookings. Bookings already made keep theirs.</p>}
        <div className="ga-actions">
          <button className="gx-btn gx-gold" disabled={desk.busy}>
            {desk.busy ? "Saving…" : room ? "Save changes" : "Add room"}
          </button>
          <button type="button" className="gx-btn gx-outline" disabled={desk.busy} onClick={desk.close}>
            Cancel
          </button>
        </div>
      </form>
    </Dialog>
  );
}

function ReleaseForm({ room, desk }) {
  const [status, setStatus] = useState("CLEANING");
  return (
    <Dialog title={`Bring room ${room.roomNumber} back`} busy={desk.busy} onClose={desk.close}>
      <form
        onSubmit={(e) => {
          e.preventDefault();
          desk.releaseRoom(room, status);
        }}
      >
        <Feedback m={{ error: desk.error }} />
        <div className="rm-choice" role="radiogroup" aria-label="What happens next">
          {[["CLEANING", "Clean it first"], ["AVAILABLE", "Free for guests now"]].map(([value, name]) => (
            <label key={value}>
              <input type="radio" name="status" checked={status === value} onChange={() => setStatus(value)} />
              {name}
            </label>
          ))}
        </div>
        <div className="ga-actions">
          <button className="gx-btn gx-gold" disabled={desk.busy}>
            {desk.busy ? "Saving…" : "Bring back"}
          </button>
          <button type="button" className="gx-btn gx-outline" disabled={desk.busy} onClick={desk.close}>
            Cancel
          </button>
        </div>
      </form>
    </Dialog>
  );
}

function ItemForm({ item, desk }) {
  const [requestId] = useState(newUuid);
  return (
    <Dialog variant="sheet" title={item ? "Edit item" : "Add an item"} note={item?.name} busy={desk.busy} onClose={desk.close}>
      <form
        onSubmit={(e) => {
          e.preventDefault();
          const f = new FormData(e.currentTarget);
          desk.saveItem(item, Object.fromEntries(["name", "category", "sku", "unit", "reorderLevel"].map((k) => [k, trimmed(f, k)])), requestId);
        }}
      >
        <Feedback m={{ error: desk.error }} />
        <Field title="Item name">
          <input name="name" defaultValue={item?.name || ""} required maxLength={120} pattern=".*\S.*" />
        </Field>
        <Field title="Category">
          <input name="category" defaultValue={item?.category || ""} required maxLength={60} pattern=".*\S.*" placeholder="Linen, cleaning, minibar" />
        </Field>
        <Field title="Item code">
          <input name="sku" defaultValue={item?.sku || ""} required maxLength={40} pattern=".*\S.*" />
        </Field>
        <Field title="Counted in">
          <input name="unit" defaultValue={item?.unit || "pcs"} required maxLength={30} pattern=".*\S.*" />
        </Field>
        <Field title="Reorder when stock falls to">
          <input name="reorderLevel" type="number" inputMode="numeric" min="0" max="1000000" step="1" defaultValue={item?.reorder_level ?? 10} required />
        </Field>
        <div className="ga-actions">
          <button className="gx-btn gx-gold" disabled={desk.busy}>
            {desk.busy ? "Saving…" : item ? "Save changes" : "Add item"}
          </button>
          <button type="button" className="gx-btn gx-outline" disabled={desk.busy} onClick={desk.close}>
            Cancel
          </button>
        </div>
      </form>
    </Dialog>
  );
}

/** The one form or question that is open. */
export function RoomDialogs({ ask, rooms, desk }) {
  if (!ask) return null;
  return (
    <div className="fd-dialogs">
      {ask.type === "task" && <TaskForm ask={ask} rooms={rooms} desk={desk} />}
      {ask.type === "assign" && <AssignForm task={ask.task} desk={desk} />}
      {ask.type === "stock" && <StockForm item={ask.item} desk={desk} />}
      {ask.type === "room" && <RoomForm room={ask.room} desk={desk} />}
      {ask.type === "release" && <ReleaseForm room={ask.room} desk={desk} />}
      {ask.type === "item" && <ItemForm item={ask.item} desk={desk} />}
      {ask.type === "hold" && (
        <ConfirmDialog
          dialog={{
            title: `Take room ${ask.room.roomNumber} out of use?`,
            message: "Nobody can book it until you bring it back.",
            confirmLabel: "Take out of use",
            danger: true,
          }}
          busy={desk.busy}
          onCancel={desk.close}
          onConfirm={() => desk.holdRoom(ask.room)}
        />
      )}
      {ask.type === "ready" && (
        <ConfirmDialog
          dialog={{
            title: `Room ${ask.room.roomNumber} is clean?`,
            message: "Its cleaning tasks are marked done and the room can be given to guests.",
            confirmLabel: "Mark clean",
          }}
          busy={desk.busy}
          onCancel={desk.close}
          onConfirm={() => desk.markClean(ask.room)}
        />
      )}
    </div>
  );
}
