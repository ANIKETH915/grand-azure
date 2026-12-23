import { useSession } from "../context/SessionContext.jsx";
import { reception, inventory, allowed } from "../components/staff/workspaceConstants.js";
import { hotelToday, nextDay } from "../utils/stay.js";
import { useSnapshot, useNames } from "./useSnapshot.js";

/** Everything the Today page counts, worked out from the live bookings and rooms. */
export function useToday() {
  const { account } = useSession();
  const canRooms = allowed(inventory, account);
  const canReceive = allowed(reception, account);
  const rooms = useSnapshot("/rooms", canRooms, true);
  const bookings = useSnapshot("/bookings", canReceive, true);
  const names = useNames(canReceive);
  const today = hotelToday();

  const b = bookings.rows || [];
  const r = rooms.rows || [];
  const arrivals = b
    .filter((x) => x.bookingStatus === "CONFIRMED" && x.checkIn <= today)
    .sort((x, y) => x.checkIn.localeCompare(y.checkIn));
  const staying = b.filter((x) => x.bookingStatus === "CHECKED_IN");
  const departures = staying
    .filter((x) => x.checkOut <= today)
    .sort((x, y) => x.checkOut.localeCompare(y.checkOut));

  const days = [today];
  for (let i = 1; i < 7; i++) days.push(nextDay(days[i - 1]));
  const schedule = days.map((day) => ({
    day,
    in: b.filter((x) => x.bookingStatus === "CONFIRMED" && x.checkIn === day).length,
    out: b.filter((x) => ["CONFIRMED", "CHECKED_IN"].includes(x.bookingStatus) && x.checkOut === day).length,
  }));

  return {
    account,
    canRooms,
    today,
    rooms,
    bookings,
    names,
    arrivals,
    departures,
    staying,
    schedule,
    roomById: new Map(r.map((x) => [x.roomId, x])),
    free: r.filter((x) => x.status === "AVAILABLE").length,
    occupied: r.filter((x) => x.status === "OCCUPIED").length,
    // A partial list is never shown as an exact count.
    bookingsKnown: Boolean(bookings.rows) && !bookings.partial,
    roomsKnown: Boolean(rooms.rows) && !rooms.partial,
  };
}

export function greeting() {
  const hour = Number(
    new Intl.DateTimeFormat("en-GB", { hour: "2-digit", hourCycle: "h23", timeZone: "Asia/Kolkata" }).format(new Date())
  );
  return hour < 12 ? "Good morning" : hour < 17 ? "Good afternoon" : "Good evening";
}
