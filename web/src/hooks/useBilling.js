import { useEffect, useRef, useState } from "react";
import { useSession } from "../context/SessionContext.jsx";
import { newUuid } from "../services/apiClient.js";
import { formatDate } from "../utils/displayDate.js";
import { hotelToday } from "../utils/stay.js";
import { pagesOf, bytesOf } from "../utils/invoicePages.js";

/**
 * Loads something for one key. While another key is asked for, nothing of the old one is returned,
 * so a figure can never appear beside the wrong guest. The same key keeps its data while it refreshes.
 */
export function useKeyed(key, load, stamp, wait = 0) {
  const [again, setAgain] = useState(0);
  const [result, setResult] = useState({ key: "" });
  const [busy, setBusy] = useState(false);
  const latest = useRef(load);
  latest.current = load;

  useEffect(() => {
    if (!key) return;
    const c = new AbortController();
    setBusy(true);
    const timer = setTimeout(() => {
      latest
        .current(c.signal)
        .then((data) => !c.signal.aborted && setResult({ key, data, error: "" }))
        .catch((e) => {
          if (!c.signal.aborted) setResult((old) => ({ key, data: old.key === key ? old.data : undefined, error: e.message || "Could not load this." }));
        })
        .finally(() => !c.signal.aborted && setBusy(false));
    }, wait);
    return () => {
      clearTimeout(timer);
      c.abort();
    };
  }, [key, stamp, again]);

  const mine = Boolean(key) && result.key === key;
  return {
    data: mine ? result.data : undefined,
    error: mine ? result.error : "",
    loading: Boolean(key) && (busy || !mine),
    reload: () => setAgain((n) => n + 1),
  };
}

const q = encodeURIComponent;

/** The server's own figures for one bill, for the statement beside the ledger. */
export function useStatement(id, stamp) {
  const { call } = useSession();
  return useKeyed(id ? "s" + id : "", (signal) => call(`/operations/bill?bookingId=${q(id)}`, { signal }).then((rows) => rows[0] || null), stamp, 120);
}

/** A whole folio: the bill and its lines, the payments, and the booking it belongs to. */
export function useFolio(id, stamp) {
  const { call } = useSession();
  return useKeyed(
    id ? "f" + id : "",
    async (signal) => {
      const [bill, payments, stay] = await Promise.all([
        call(`/operations/bill?bookingId=${q(id)}`, { signal }),
        call(`/operations/payments?bookingId=${q(id)}`, { signal }),
        call(`/operations/folios?bookingId=${q(id)}&limit=1`, { signal }),
      ]);
      return { bill: bill[0] || null, lines: bill.slice(1), payments, stay: stay.find((f) => String(f.booking_id) === String(id)) || null };
    },
    stamp
  );
}

/** Hotel-wide numbers of bills in each payment state, counted by the server, never from one page. */
const STATES = ["PENDING", "PARTIAL", "PAID", "REFUNDED"];
export function useBillCounts(search, stamp, enabled) {
  const { call } = useSession();
  const text = search.trim();
  return useKeyed(
    enabled ? "c" + text : "",
    async (signal) => {
      const count = (state) => {
        const params = new URLSearchParams({ ...(text && { q: text }), ...(state && { paymentStatus: state }) });
        return call("/operations/folios-count" + (params.size ? "?" + params : ""), { signal }).then((rows) => Number(rows[0].total));
      };
      const [all, ...rest] = await Promise.all([count(""), ...STATES.map(count)]);
      return { all, ...Object.fromEntries(STATES.map((s, i) => [s, rest[i]])) };
    },
    stamp,
    60
  );
}

/** The issued invoice exactly as the server's PDF has it, page by page. */
export function useInvoicePdf(id) {
  const { call } = useSession();
  const pdf = useKeyed(
    id ? "p" + id : "",
    async (signal) => {
      const { pdf: text, filename } = await call(`/operations/invoice/${q(id)}`, { signal });
      const bytes = bytesOf(text);
      return { bytes, filename, images: pagesOf(bytes) };
    },
    0,
    180
  );
  const [pages, setPages] = useState({ from: null, urls: [] });
  useEffect(() => {
    if (!pdf.data) return;
    const urls = pdf.data.images.map((page) => URL.createObjectURL(new Blob([page], { type: "image/jpeg" })));
    setPages({ from: pdf.data, urls });
    return () => urls.forEach((url) => URL.revokeObjectURL(url));
  }, [pdf.data]);
  return { ...pdf, pages: pdf.data && pages.from === pdf.data ? pages.urls : [] };
}

/** Ticks every half minute while the page is in view, so money figures do not go stale. */
export function useTicker() {
  const [tick, setTick] = useState(0);
  useEffect(() => {
    const timer = setInterval(() => !document.hidden && setTick((n) => n + 1), 30000);
    return () => clearInterval(timer);
  }, []);
  return tick;
}

/** Once today is closed, the server counts new money towards the next day. Say so, or the totals look wrong. */
export const nextDayNote = (saved) =>
  saved?.businessDate > hotelToday() ? ` Today is already closed, so this counts towards ${formatDate(saved.businessDate)}.` : "";

/**
 * Sends one money action at a time. The same request number is used until the server says it worked,
 * so trying again after a lost answer can never record a payment twice.
 */
export function useBillingAction(onSettled) {
  const { call } = useSession();
  const lock = useRef(false);
  const requestId = useRef("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  async function post(action, body, done) {
    if (lock.current) return false;
    lock.current = true;
    requestId.current ||= newUuid();
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const saved = await call("/operations/" + action, { method: "POST", body: { ...body, requestId: requestId.current } });
      requestId.current = "";
      setNotice(done + nextDayNote(saved));
      return true;
    } catch (e) {
      setError(e.message);
      return false;
    } finally {
      lock.current = false;
      setBusy(false);
      onSettled();
    }
  }

  return {
    post,
    busy,
    error,
    notice,
    /** A new form or question starts with a clean slate and its own request number. */
    begin: () => {
      requestId.current = newUuid();
      setError("");
      setNotice("");
    },
    clear: () => {
      setError("");
      setNotice("");
    },
  };
}
