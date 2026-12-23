import { useEffect, useState } from "react";
import { useSession } from "../context/SessionContext.jsx";
export
// Bounded, read-only operational snapshot using the existing paginated endpoints.
// A partial snapshot is never displayed as an exact hotel-wide count.
function useSnapshot(path, enabled = true, auto = false) {
  const {
    call
  } = useSession();
  const [version, bump] = useState(0),
    [result, setResult] = useState({
      key: '',
      rows: null,
      error: '',
      partial: false
    });
  const key = path + ':' + version + ':' + enabled;
  useEffect(() => {
    if (!enabled) return;
    const c = new AbortController();
    let active = true,
      inFlight = false;
    const fetchSnapshot = async () => {
      if (inFlight || !active) return;
      inFlight = true;
      try {
        const rows = [];
        let partial = false;
        for (let offset = 0; offset <= 2000; offset += 100) {
          const batch = await call(path + (path.includes('?') ? '&' : '?') + 'limit=100&offset=' + offset, {
            signal: c.signal
          });
          if (!Array.isArray(batch)) throw new Error('Unexpected records response.');
          if (offset === 2000) {
            partial = batch.length > 0;
            break;
          }
          rows.push(...batch);
          if (batch.length < 100) break;
        }
        if (active) setResult({
          key,
          rows,
          error: '',
          partial
        });
      } catch (e) {
        if (active && !c.signal.aborted) setResult({
          key,
          rows: null,
          error: e.message,
          partial: false
        });
      } finally {
        inFlight = false;
      }
    };
    fetchSnapshot();
    const timer = auto ? setInterval(() => {
      if (!document.hidden) fetchSnapshot();
    }, 30000) : null;
    return () => {
      active = false;
      c.abort();
      if (timer) clearInterval(timer);
    };
  }, [call, path, enabled, key, auto]);
  return {
    ...(result.key === key ? result : {
      rows: null,
      error: '',
      partial: false
    }),
    reload: () => bump(v => v + 1)
  };
}
export function useNames(enabled = true) {
  const guests = useSnapshot('/guests', enabled),
    rooms = useSnapshot('/rooms', enabled);
  const gm = new Map((guests.rows || []).map(g => [g.customerId, g.fullName])),
    rm = new Map((rooms.rows || []).map(r => [r.roomId, r.roomNumber]));
  return {
    guest: id => gm.get(id) || 'Guest #' + id,
    room: id => rm.get(id) || 'Room #' + id,
    rooms: rooms.rows,
    contact: id => (guests.rows || []).find(g => g.customerId === id),
    loading: enabled && guests.rows === null && !guests.error
  };
}
