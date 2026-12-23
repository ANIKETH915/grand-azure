import { Link } from "react-router-dom";
import { AlertTriangle, Check, CircleCheck, Clock, ReceiptText, Search } from "lucide-react";
import { SampleBadge } from "../staff/WorkspaceUI.jsx";
import { label } from "../../services/apiClient.js";
import { formatDate, nightsText } from "../../utils/displayDate.js";
import { ROOM_STATE_NAMES } from "../staff/workspaceConstants.js";
import { DataState, Panel, StatusChip } from "./Panel.jsx";

const LIMIT = 6;
const PAID_TEXT = { PENDING: "Nothing paid yet", PARTIAL: "Part of the bill paid", PAID: "Bill paid" };
const paidText = (status) => PAID_TEXT[status] || label(status);

function arrivalState(stay, room, today) {
  if (stay.checkIn < today) return { tone: "bad", icon: Clock, text: "Late", note: `Was due ${formatDate(stay.checkIn)}` };
  if (room && room.status !== "AVAILABLE") {
    return { tone: "warn", icon: AlertTriangle, text: "Room not ready", note: ROOM_STATE_NAMES[room.status] || label(room.status) };
  }
  return { tone: "good", icon: CircleCheck, text: "Confirmed", note: paidText(stay.paymentStatus) };
}

function departureState(stay, today) {
  const overdue = stay.checkOut < today ? `Was due out ${formatDate(stay.checkOut)}` : "";
  return stay.paymentStatus === "PAID"
    ? { tone: "good", icon: CircleCheck, text: "Bill paid", note: overdue || "Ready to check out" }
    : { tone: "warn", icon: AlertTriangle, text: "Bill not settled", note: overdue || paidText(stay.paymentStatus) };
}

function Stay({ stay, data, state, action }) {
  const { names, roomById } = data;
  const room = roomById.get(stay.roomId);
  return (
    <li className="ws-stay">
      <div className="ws-stay-who">
        {names.loading ? (
          <i className="ws-shimmer" aria-label="Loading the name" />
        ) : (
          <strong>{names.guest(stay.customerId)}</strong>
        )}
        <SampleBadge kind="bookings" id={stay.bookingId} />
      </div>
      <div>
        <b>{room ? `Room ${room.roomNumber}` : names.room(stay.roomId)}</b>
        {room && (
          <small>
            {label(room.roomType)}, floor {room.floor}
          </small>
        )}
      </div>
      <div>
        <b>
          {stay.guestCount} {stay.guestCount === 1 ? "guest" : "guests"}
        </b>
        <small>{nightsText(stay.checkIn, stay.checkOut)}</small>
      </div>
      <div>
        <StatusChip tone={state.tone} icon={state.icon}>
          {state.text}
        </StatusChip>
        <small>{state.note}</small>
      </div>
      {action}
    </li>
  );
}

function Movement({ kind, title, note, rows, moreTo, empty, children }) {
  return (
    <div className={"ws-move is-" + kind}>
      <h3>
        {title} <span>{note}</span>
      </h3>
      {rows.length ? <ul>{rows.slice(0, LIMIT).map(children)}</ul> : <p className="ws-hint">{empty}</p>}
      {rows.length > LIMIT && (
        <Link className="gx-link" to={moreTo}>
          See all {rows.length}
        </Link>
      )}
    </div>
  );
}

export function GuestMovement({ data }) {
  const { arrivals, departures, bookings, today, roomById } = data;
  return (
    <Panel id="ws-movement" eyebrow="Arrivals and departures" title="Guest movement" className="ws-movement">
      <DataState data={bookings} what="bookings" lines={4} />
      {bookings.rows && (
        <div className="ws-moves">
          <Movement
            kind="in"
            title="Arrivals"
            note="due today"
            rows={arrivals}
            moreTo="/staff/front-desk?tab=arrivals"
            empty="Nobody else is due to arrive today."
          >
            {(stay) => {
              const ended = stay.checkOut <= today;
              return (
                <Stay
                  key={stay.bookingId}
                  stay={stay}
                  data={data}
                  state={arrivalState(stay, roomById.get(stay.roomId), today)}
                  action={
                    <Link
                      className={"gx-btn " + (ended ? "gx-outline" : "gx-gold")}
                      to={`/staff/front-desk?tab=arrivals&booking=${stay.bookingId}`}
                    >
                      {ended ? <Search size={15} aria-hidden="true" /> : <Check size={15} aria-hidden="true" />}
                      {ended ? "Review" : "Check in"}
                    </Link>
                  }
                />
              );
            }}
          </Movement>
          <Movement
            kind="out"
            title="Departures"
            note="due out today"
            rows={departures}
            moreTo="/staff/front-desk?tab=departures"
            empty="Nobody else is due to leave today."
          >
            {(stay) => {
              const paid = stay.paymentStatus === "PAID";
              return (
                <Stay
                  key={stay.bookingId}
                  stay={stay}
                  data={data}
                  state={departureState(stay, today)}
                  action={
                    <Link
                      className={"gx-btn " + (paid ? "gx-gold" : "gx-outline")}
                      to={
                        paid
                          ? `/staff/front-desk?tab=departures&booking=${stay.bookingId}`
                          : `/staff/billing?booking=${stay.bookingId}`
                      }
                    >
                      {paid ? <Check size={15} aria-hidden="true" /> : <ReceiptText size={15} aria-hidden="true" />}
                      {paid ? "Check out" : "Open bill"}
                    </Link>
                  }
                />
              );
            }}
          </Movement>
        </div>
      )}
    </Panel>
  );
}
