import { Link } from "react-router-dom";
import { BedDouble } from "lucide-react";
import { money } from "../../services/apiClient.js";
import { formatDate, nightsText } from "../../utils/displayDate.js";
import { DataState } from "../workspace/Panel.jsx";
import { byNumber, DoorIcon, stateOf } from "../workspace/RoomMap.jsx";
import { useTooltip } from "../workspace/Tooltip.jsx";
import { BookingActions } from "./BookingActions.jsx";
import { BillFacts } from "./BillFacts.jsx";
import { BookingChip, DetailPane, dueText, Empty, Facts, guestsText, Paper, PaymentChip, pickWithArrows } from "./parts.jsx";

/** Staying now: the hotel's floors, with a door for every guest in the house. */
export function GuestDirectory({ desk, view }) {
  const { names, today, setDetail, arrivalsList } = desk;
  const { rows, shown, picked, filtered, rooms, roomOf, roomName, roomType, openDetails, bill } = view;
  const { tip, bubble } = useTooltip();
  const all = rooms.rows || [];

  // Floors come from the rooms themselves. While searching, only floors with a match are drawn.
  const floorOf = (b) => roomOf(b)?.floor ?? null;
  const floors = [...new Set([...rows.map(floorOf), ...(filtered ? [] : all.map((r) => r.floor))])].sort((a, b) => (b ?? -Infinity) - (a ?? -Infinity));
  const taken = new Set(desk.inHouseList.map((b) => b.roomId));
  const expected = new Map(arrivalsList.map((b) => [b.roomId, b]));

  if (!rows.length && (filtered || !all.length)) {
    return <Empty icon={BedDouble} title={filtered ? "No guests match. Try a different name or room." : "Nobody is staying right now."} />;
  }

  return (
    <div className="fd-split">
      <section className="fd-directory" aria-label="Guests by floor">
        {rooms.error && <DataState data={rooms} what="rooms" />}
        <ol className="fd-scroll fd-floors" onKeyDown={pickWithArrows}>
          {floors.map((floor) => {
            const guests = rows.filter((b) => floorOf(b) === floor);
            const others = filtered ? [] : all.filter((r) => r.floor === floor && !taken.has(r.roomId)).sort(byNumber);
            return (
              <li key={String(floor)} className={"fd-floor" + (guests.length ? " has-guests" : "")}>
                <h3>
                  <span className="sr-only">{floor === null ? "Floor not known" : "Floor "}</span>
                  <span aria-hidden={floor === null}>{floor ?? "?"}</span>
                </h3>
                <div>
                  {guests.length > 0 && (
                    <ul className="fd-doors">
                      {guests.map((b) => (
                        <li key={b.bookingId}>
                          <button
                            type="button"
                            data-pick={b.bookingId}
                            className={"fd-guest" + (b === shown ? " is-on" : "")}
                            aria-pressed={b === shown}
                            onClick={() => setDetail(b.bookingId)}
                          >
                            <DoorIcon />
                            <span>
                              <strong>
                                {roomName(b)}
                                <i>{roomType(b)}</i>
                              </strong>
                              <span>{names.guest(b.customerId)}</span>
                              <small className={b.checkOut < today ? "is-late" : ""}>{dueText(b, today)}</small>
                            </span>
                            <PaymentChip status={b.paymentStatus} />
                          </button>
                        </li>
                      ))}
                    </ul>
                  )}
                  {others.length > 0 && (
                    <div className="fd-others">
                      <span>{guests.length ? "Other rooms" : "No guests"}</span>
                      <ul>
                        {others.map((r) => {
                          const s = stateOf(r);
                          const due = expected.get(r.roomId);
                          const note = due ? `Expecting ${names.guest(due.customerId)}` : "";
                          return (
                            <li key={r.roomId}>
                              <Link
                                className={"fd-minidoor is-" + s.tone}
                                to="/staff/rooms"
                                state={{ room: r.roomNumber }}
                                aria-label={`Room ${r.roomNumber}, ${s.name}${note ? ". " + note : ""}`}
                                {...tip(
                                  <>
                                    <b>Room {r.roomNumber}</b>
                                    <span>{s.name}</span>
                                    {note && <span>{note}</span>}
                                  </>,
                                  r.roomId
                                )}
                              >
                                {r.roomNumber}
                              </Link>
                            </li>
                          );
                        })}
                      </ul>
                    </div>
                  )}
                </div>
              </li>
            );
          })}
        </ol>
        {bubble}
      </section>

      {shown && (
        <DetailPane open={picked} name="Selected guest" stamp={shown.bookingId} onClose={() => setDetail(null)}>
          <Paper title={names.guest(shown.customerId)} reference={`Booking #${shown.bookingId}`} note={[roomName(shown), roomType(shown)].filter(Boolean).join(", ")}>
            <div className="fd-chips">
              <BookingChip booking={shown} today={today} />
              <PaymentChip status={shown.paymentStatus} />
            </div>
            <Facts
              rows={[
                ["In the hotel since", formatDate(shown.checkIn)],
                ["Leaves", formatDate(shown.checkOut)],
                ["Stay", nightsText(shown.checkIn, shown.checkOut)],
                ["Guests", guestsText(shown.guestCount)],
                ["Room total", money(shown.totalAmount)],
              ]}
            />
            <BillFacts state={bill} short />
            <BookingActions desk={desk} booking={shown} bill={bill.bill} onDetails={openDetails} />
          </Paper>
        </DetailPane>
      )}
      {!shown && <Empty icon={BedDouble} title="Nobody is staying right now." />}
    </div>
  );
}
