import { useEffect, useRef, useState } from "react";
import { useSession } from "../context/SessionContext.jsx";
import { hotelToday } from "../utils/stay.js";
import { useSnapshot } from "./useSnapshot.js";

/** A snapshot that keeps its last good rows on screen while it refreshes or if a refresh fails. */
export function useKeptRows(path, enabled = true) {
  const snap = useSnapshot(path, enabled, true);
  const last = useRef(null);
  if (snap.rows) last.current = snap;
  return {
    ...snap,
    rows: last.current?.rows ?? null,
    partial: last.current?.partial ?? false,
    busy: enabled && !snap.rows && !snap.error && Boolean(last.current),
  };
}

/** Who is in the room now or, when it is empty, who has booked it next. Only ever answers for the room asked about. */
export function useRoomStay(room, stamp) {
  const { call } = useSession();
  const [result, setResult] = useState({ key: "" });
  const inside = room?.status === "OCCUPIED";
  const key = room ? [room.roomId, room.status, stamp].join(":") : "";

  useEffect(() => {
    if (!key) return;
    const c = new AbortController();
    const q = new URLSearchParams({ roomNumber: room.roomNumber, status: inside ? "CHECKED_IN" : "CONFIRMED", limit: "100" });
    call("/operations/folios?" + q, { signal: c.signal })
      .then((rows) => {
        // The server matches part of a number, so 10 also finds 101.
        const mine = rows
          .filter((f) => f.room_id === room.roomId && (inside || f.check_in >= hotelToday()))
          .sort((a, b) => a.check_in.localeCompare(b.check_in));
        setResult({ key, stay: mine[0] || null });
      })
      .catch((e) => {
        if (!c.signal.aborted) setResult({ key, error: e.message });
      });
    return () => c.abort();
  }, [call, key]);

  const mine = result.key === key;
  return { inside, stay: mine ? result.stay : null, error: mine ? result.error : "", loading: Boolean(key) && !mine };
}
