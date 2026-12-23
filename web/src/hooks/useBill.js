import { useEffect, useState } from "react";
import { useSession } from "../context/SessionContext.jsx";

const NONE = { key: "", bill: null, error: "" };

/** The live bill of a guest who is staying. Read only: it never opens a bill that is not open yet. */
export function useBill(booking, stamp = 0) {
  const { call } = useSession();
  const [again, setAgain] = useState(0);
  const [result, setResult] = useState(NONE);
  const id = booking?.bookingStatus === "CHECKED_IN" ? booking.bookingId : null;
  const key = id ? [id, booking.paymentStatus, stamp, again].join(":") : "";

  useEffect(() => {
    if (!id) return;
    const ac = new AbortController();
    let active = true;
    call(`/operations/bill?bookingId=${encodeURIComponent(id)}`, { signal: ac.signal })
      .then((rows) => active && setResult({ key, bill: rows?.[0] || null, error: "" }))
      .catch((e) => {
        if (active && !ac.signal.aborted) setResult({ key, bill: null, error: e.message || "Could not load the bill." });
      });
    return () => {
      active = false;
      ac.abort();
    };
  }, [call, id, key]);

  const current = result.key === key ? result : NONE;
  return {
    bill: current.bill,
    error: current.error,
    loading: Boolean(id) && result.key !== key,
    reload: () => setAgain((v) => v + 1),
  };
}
