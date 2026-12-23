import { useEffect, useRef } from "react";
import { motion } from "motion/react";
import { AlertTriangle, Ban, BedDouble, CalendarCheck, Check, CircleCheck, CircleDashed, Clock, LogOut, X } from "lucide-react";
import { label } from "../../services/apiClient.js";
import { formatDate } from "../../utils/displayDate.js";
import { ArchEmblem } from "../workspace/WorkspaceSidebar.jsx";
import { StatusChip } from "../workspace/Panel.jsx";

/* ---- What a booking's status means, said the same way everywhere ---- */
export function bookingState(b, today) {
  if (b.bookingStatus === "CONFIRMED") {
    if (b.checkIn < today) return { key: "late", tone: "bad", icon: Clock, text: b.checkOut > today ? "Late" : "Didn’t arrive" };
    if (b.checkIn === today) return { key: "confirmed", tone: "good", icon: CalendarCheck, text: "Arriving today" };
    return { key: "confirmed", tone: "good", icon: CalendarCheck, text: "Confirmed" };
  }
  if (b.bookingStatus === "CHECKED_IN") {
    if (b.checkOut < today) return { key: "in", tone: "bad", icon: Clock, text: "Overdue to leave" };
    if (b.checkOut === today) return { key: "in", tone: "info", icon: LogOut, text: "Leaving today" };
    return { key: "in", tone: "info", icon: BedDouble, text: "Checked in" };
  }
  if (b.bookingStatus === "CHECKED_OUT") return { key: "out", tone: "plain", icon: Check, text: "Checked out" };
  if (b.bookingStatus === "CANCELLED") return { key: "cancelled", tone: "bad", icon: Ban, text: "Cancelled" };
  return { key: "out", tone: "plain", text: label(b.bookingStatus) };
}

const PAYMENT = {
  PAID: { tone: "good", icon: CircleCheck, text: "Paid" },
  PARTIAL: { tone: "warn", icon: CircleDashed, text: "Part paid" },
  PENDING: { tone: "warn", icon: AlertTriangle, text: "Not paid" },
  REFUNDED: { tone: "plain", text: "Refunded" },
};

export function BookingChip({ booking, today }) {
  const s = bookingState(booking, today);
  return (
    <StatusChip tone={s.tone} icon={s.icon}>
      {s.text}
    </StatusChip>
  );
}

export function PaymentChip({ status }) {
  const p = PAYMENT[status] || { tone: "plain", text: label(status) };
  return (
    <StatusChip tone={p.tone} icon={p.icon}>
      {p.text}
    </StatusChip>
  );
}

/** Folios name their fields differently from bookings; the chips only need these. */
export const folioAsBooking = (f) => ({ bookingStatus: f.booking_status, checkIn: f.check_in, checkOut: f.check_out });

export const guestsText = (n) => `${n} ${Number(n) === 1 ? "guest" : "guests"}`;

/* ---- Lists you pick from ---- */

/** Arrow keys move through any list whose buttons carry `data-pick`. */
export function pickWithArrows(e) {
  const step = { ArrowDown: 1, ArrowRight: 1, ArrowUp: -1, ArrowLeft: -1 }[e.key];
  if (!step) return;
  const items = [...e.currentTarget.querySelectorAll("[data-pick]")];
  const at = items.indexOf(document.activeElement);
  const next = items[at + step];
  if (at < 0 || !next) return;
  e.preventDefault();
  next.focus();
  next.click();
}

/* ---- Papers ---- */

/** Label and value lines. Empty values are left out, never invented. */
export function Facts({ rows, className = "" }) {
  return (
    <dl className={("fd-facts " + className).trim()}>
      {rows
        .filter((r) => r && r[1] !== null && r[1] !== undefined && r[1] !== "")
        .map(([name, value, tone]) => (
          <div key={name} className={tone ? "is-" + tone : undefined}>
            <dt>{name}</dt>
            <dd>{value}</dd>
          </div>
        ))}
    </dl>
  );
}

/** The hotel's registration paper: the emblem stands in an arch on top of a double gold line. */
export function Paper({ title, reference, note, className = "", children }) {
  return (
    <article className={("fd-paper " + className).trim()}>
      <span className="fd-paper-line" aria-hidden="true" />
      <span className="fd-paper-arch" aria-hidden="true">
        <svg viewBox="0 0 116 60" fill="none" stroke="currentColor">
          <path className="fd-arch-fill" d="M9 60V52a49 49 0 0 1 98 0v8z" stroke="none" />
          <path d="M0 52.500h9.500a48.500 48.500 0 0 1 97 0H116" />
          <path d="M14 60v-8a44 44 0 0 1 88 0v8" strokeOpacity=".45" />
        </svg>
        <ArchEmblem />
      </span>
      <header>
        <h2>{title}</h2>
        {reference && <p className="fd-ref">{reference}</p>}
        {note && <p>{note}</p>}
      </header>
      {children}
    </article>
  );
}

/** Steps joined by a line. Each is done, now, warn or next. */
export function Progress({ steps, label: name }) {
  return (
    <ol className="fd-steps" aria-label={name}>
      {steps.map(({ title, note, state, icon: Icon }, i) => (
        <li key={title} className={"is-" + state} aria-current={state === "now" || state === "warn" ? "step" : undefined}>
          <motion.span className="fd-step-dot" key={state} initial={{ scale: 0.7 }} animate={{ scale: 1 }} transition={{ duration: 0.2 }} aria-hidden="true">
            {state === "done" ? <Check size={16} strokeWidth={2.6} /> : Icon ? <Icon size={16} /> : i + 1}
          </motion.span>
          <b>{title}</b>
          {note && <small>{note}</small>}
          {state === "done" && <span className="sr-only">Done</span>}
        </li>
      ))}
    </ol>
  );
}

/* ---- The right-hand side ---- */

/** Beside the list on a wide screen; a drawer over the page on a narrow one. */
export function DetailPane({ open, name, stamp, onClose, children }) {
  const ref = useRef(null);
  const close = useRef(onClose);
  close.current = onClose;

  useEffect(() => {
    const pane = ref.current;
    if (!open || !pane || getComputedStyle(pane).position !== "fixed") return;
    const from = document.activeElement;
    pane.querySelector(".fd-pane-close")?.focus();
    const onKey = (e) => {
      // A dialog on top of the drawer closes first.
      if (e.key === "Escape" && !document.body.classList.contains("ga-locked")) close.current();
    };
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("keydown", onKey);
      if (from?.isConnected) from.focus({ preventScroll: true });
    };
  }, [open]);

  return (
    <>
      {open && <div className="fd-scrim" aria-hidden="true" onClick={onClose} />}
      <aside ref={ref} className={"fd-pane" + (open ? " is-open" : "")} aria-label={name}>
        <button type="button" className="icon-button fd-pane-close" aria-label="Close details" onClick={onClose}>
          <X size={20} />
        </button>
        <motion.div key={stamp} initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ duration: 0.18 }}>
          {children}
        </motion.div>
      </aside>
    </>
  );
}

export function Empty({ icon: Icon, title, children }) {
  return (
    <div className="fd-empty">
      {Icon && <Icon size={26} strokeWidth={1.4} aria-hidden="true" />}
      <p>{title}</p>
      {children}
    </div>
  );
}

export const dueText = (b, today) =>
  b.checkOut < today ? `Was due out ${formatDate(b.checkOut)}` : b.checkOut === today ? "Leaves today" : `Leaves ${formatDate(b.checkOut)}`;
