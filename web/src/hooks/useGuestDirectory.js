import { useEffect, useState } from "react";
import { useSession } from "../context/SessionContext.jsx";
import { usePage } from "./usePage.js";

const PAGE = 50;

/** The guest list a page at a time, searched by the server, and which guest is picked from it. */
export function useGuestDirectory() {
  const [search, setSearch] = useState("");
  const [query, setQuery] = useState("");
  useEffect(() => {
    const t = setTimeout(() => setQuery(search), 220);
    return () => clearTimeout(t);
  }, [search]);

  const page = usePage("/guests", { q: query });
  const [kept, setKept] = useState(null);
  const [total, setTotal] = useState(null);
  const [pickedId, setPickedId] = useState(null);
  const [added, setAdded] = useState(null);

  // The last list stays on screen while the next one loads.
  useEffect(() => {
    if (!page.rows) return;
    setKept(page.rows);
    // The server sends no total. It is only known once the last page has been seen.
    if (page.rows.length < PAGE) setTotal(page.offset + page.rows.length);
  }, [page.rows, page.offset]);
  useEffect(() => setTotal(null), [query]);
  // Guests are listed in the order they were added, so a new one can land on a later page.
  // It waits at the top of this list until the search or page changes.
  useEffect(() => setAdded(null), [query, page.offset]);

  const listed = page.rows || kept;
  const pinned = added && listed && !listed.some((g) => g.customerId === added.customerId);
  const rows = listed && (pinned ? [added, ...listed] : listed);
  const picked = rows?.find((g) => g.customerId === pickedId);

  function reload() {
    setTotal(null);
    page.reload();
  }

  return {
    search,
    setSearch,
    searched: Boolean(query.trim()),
    rows,
    total,
    error: page.error,
    loading: !page.rows && !page.error,
    offset: page.offset,
    listed: listed?.length || 0,
    hasNext: Boolean(page.rows) && page.rows.length === PAGE,
    previous: () => page.setOffset((v) => Math.max(0, v - PAGE)),
    next: () => page.setOffset((v) => v + PAGE),
    addedId: pinned ? added.customerId : null,
    picked,
    shown: picked || rows?.[0],
    pick: setPickedId,
    reload,
    /** Takes in a guest the server has just saved. */
    saved(guest, isNew) {
      if (isNew) setAdded(guest);
      else {
        setKept(listed && listed.map((g) => (g.customerId === guest.customerId ? guest : g)));
        setAdded((a) => (a?.customerId === guest.customerId ? guest : a));
      }
      setPickedId(guest.customerId);
      reload();
    },
  };
}

/** One guest by number. The API has no single-guest address, but its search also matches the number. */
export function useGuest(id, known) {
  const { call } = useSession();
  const [version, bump] = useState(0);
  const [found, setFound] = useState({ id: null, guest: null, error: "" });
  const needed = Boolean(id) && known?.customerId !== id;

  useEffect(() => {
    if (!needed) return;
    const c = new AbortController();
    let active = true;
    (async () => {
      // Other guests can match too, through a phone number for one, so look for the exact number.
      for (let offset = 0; offset <= 2000; offset += 100) {
        const rows = await call(`/guests?q=${id}&limit=100&offset=${offset}`, { signal: c.signal });
        const guest = rows.find((g) => g.customerId === id);
        if (guest || rows.length < 100) return guest || null;
      }
      return null;
    })()
      .then((guest) => active && setFound({ id, guest, error: "" }))
      .catch((e) => active && !c.signal.aborted && setFound({ id, guest: null, error: e.message }));
    return () => {
      active = false;
      c.abort();
    };
  }, [call, id, needed, version]);

  if (!needed) return { guest: known, loading: false, error: "" };
  const ready = found.id === id;
  return {
    guest: ready ? found.guest : null,
    error: ready ? found.error : "",
    loading: !ready,
    reload: () => {
      setFound({ id: null, guest: null, error: "" });
      bump((v) => v + 1);
    },
  };
}
