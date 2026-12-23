import { useEffect, useState } from "react";
import { label } from "../../services/apiClient.js";
import { StatusChip } from "../workspace/Panel.jsx";
import { ROOM_STATE_NAMES } from "../staff/workspaceConstants.js";

/* ---- Wording shared by the four views ---- */
const TONES = { AVAILABLE: "good", OCCUPIED: "info", CLEANING: "warn", MAINTENANCE: "bad" };
export const roomState = (status) => ({ name: ROOM_STATE_NAMES[status] || label(status), tone: TONES[status] || "plain" });

const TASK_STATES = {
  OPEN: { name: "To start", tone: "warn" },
  IN_PROGRESS: { name: "Under way", tone: "info" },
  COMPLETED: { name: "Finished", tone: "good" },
};
export const taskState = (status) => TASK_STATES[status] || { name: label(status), tone: "plain" };
export const isOpen = (task) => task.status !== "COMPLETED";

export const TASK_KINDS = { HOUSEKEEPING: "Cleaning", MAINTENANCE: "Repair", GUEST_REQUEST: "Guest request" };

export const sleepsText = (n) => `${n} ${Number(n) === 1 ? "guest" : "guests"}`;
export const byText = (a, b) => String(a).localeCompare(String(b), undefined, { numeric: true });

const RANK = { URGENT: 0, HIGH: 1, NORMAL: 2 };
/** Most pressing first, then the one that has waited longest. */
export const byUrgency = (a, b) => (RANK[a.priority] ?? 3) - (RANK[b.priority] ?? 3) || a.id - b.id;

export const matchesRoom = (number, query) => String(number).toLowerCase().includes(query.trim().toLowerCase());

/* ---- Drawings ---- */

/** An arched panel door. The picked room's door turns navy and gold. */
export function RoomDoor({ on = false }) {
  return (
    <svg className={"rm-door" + (on ? " is-on" : "")} viewBox="0 0 44 62" fill="none" stroke="currentColor" aria-hidden="true">
      <path className="rm-door-frame" d="M2.500 61V22.500a19.500 19.500 0 0 1 39 0V61z" />
      <path className="rm-door-leaf" d="M7 61V22.500a15 15 0 0 1 30 0V61z" />
      <path d="M7 25h30M17 25a5 5 0 0 1 10 0M22 20V7.500M18.300 21.500 11 12.500M25.700 21.500l7.300-9M22 25v36" />
      <path d="M10.500 29h8v11h-8zM25.500 29h8v11h-8zM10.500 44.500h8v12h-8zM25.500 44.500h8v12h-8z" strokeOpacity=".75" />
      <path d="M0 61.300h44" />
      <circle cx="24" cy="42.300" r="1" fill="currentColor" stroke="none" />
    </svg>
  );
}

/** The engraved number plate beside a hotel door. */
export function RoomPlaque({ number }) {
  return (
    <span className="rm-plaque">
      <b>{number}</b>
    </span>
  );
}

/** Navy sign with cut corners that names the paper below it. */
export function RoomSign({ title, note, children }) {
  return (
    <header className="rm-sign">
      <h2>{title}</h2>
      {note && <p>{note}</p>}
      {children}
    </header>
  );
}

/** Stepped gold lines running round a whole document. */
export function CornerFrame() {
  return (
    <span className="rm-frame" aria-hidden="true">
      {["tl", "tr", "bl", "br"].map((at) => (
        <svg key={at} className={"is-" + at} viewBox="0 0 34 34" fill="none" stroke="currentColor">
          <path d="M.5 34V12.500h6v-6h6v-6H34M6.500 34V18.500h12v-12H34M.5 .5h6v6h-6z" />
        </svg>
      ))}
    </span>
  );
}

export function Flourish() {
  return (
    <svg className="rm-flourish" viewBox="0 0 92 14" fill="none" stroke="currentColor" aria-hidden="true">
      <path d="M0 13.500h92M14 10.500h64M28 7.500h36M46 .8l5 5-5 5-5-5zM37 5.800h4M51 5.800h4" />
    </svg>
  );
}

/* ---- Status ---- */
export function StateChip({ state }) {
  return (
    <StatusChip tone={state.tone}>
      <i className="rm-dot" aria-hidden="true" />
      {state.name}
    </StatusChip>
  );
}

/** Priority is only worth a mark when it is above normal. */
export function PriorityChip({ value }) {
  if (value !== "HIGH" && value !== "URGENT") return null;
  return <StatusChip tone={value === "URGENT" ? "bad" : "warn"}>{value === "URGENT" ? "Urgent" : "High priority"}</StatusChip>;
}

/** One bar of counts. Each count is also the filter for what it counts. */
export function StatusSummary({ name, items, value, onChange, partial = false }) {
  return (
    <div className="rm-summary" role="group" aria-label={name}>
      {items.map(({ key, title, count, tone }) => (
        <button key={key || "all"} type="button" aria-pressed={value === key} onClick={() => onChange(value === key ? "" : key)}>
          {tone && <i className={"rm-dot is-" + tone} aria-hidden="true" />}
          {title} <b>{count ?? "–"}{partial && count !== undefined ? "+" : ""}</b>
        </button>
      ))}
    </div>
  );
}

/* ---- Behaviour ---- */

/** The paper sits beside the list on a wide screen and only becomes a drawer on a narrow one. */
const NARROW = "(max-width: 1100px)";
export function useDrawer() {
  const [open, setOpen] = useState(false);
  const [narrow, setNarrow] = useState(() => window.matchMedia(NARROW).matches);
  useEffect(() => {
    const media = window.matchMedia(NARROW);
    const onChange = () => {
      setOpen(false);
      setNarrow(media.matches);
    };
    media.addEventListener("change", onChange);
    return () => media.removeEventListener("change", onChange);
  }, []);
  return { open, narrow, show: () => setOpen(window.matchMedia(NARROW).matches), close: () => setOpen(false) };
}
