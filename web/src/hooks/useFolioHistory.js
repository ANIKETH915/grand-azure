import { useCallback, useEffect, useState } from "react";
import { useSession } from "../context/SessionContext.jsx";
import { hotelToday } from "../utils/stay.js";

export function buildYearOptions(spanBack = 12) {
  const current = Number(hotelToday().slice(0, 4));
  const years = [];
  for (let y = current + 1; y >= current - spanBack; y--) years.push(y);
  return years;
}

export function useFolioHistory({ enabled = true, pageSize = 20, fixed = {}, initial = {} } = {}) {
  const { call } = useSession();
  const [filters, setFilters] = useState({
    q: "",
    status: "",
    paymentStatus: "",
    year: "",
    from: "",
    to: "",
    checkIn: "",
    checkOut: "",
    ...initial,
  });
  const [offset, setOffset] = useState(0);
  const [version, setVersion] = useState(0);
  const [rows, setRows] = useState(null);
  const [total, setTotal] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  const merged = { ...filters, ...fixed };
  const serialized = JSON.stringify({ merged, offset, pageSize, version, enabled });

  const updateFilter = useCallback((patch) => {
    setOffset(0);
    setFilters((prev) => ({ ...prev, ...patch }));
  }, []);

  const resetFilters = useCallback(
    (overrides = {}) => {
      setOffset(0);
      setError("");
      setFilters({
        q: "",
        status: "",
        paymentStatus: "",
        year: "",
        from: "",
        to: "",
        checkIn: "",
        checkOut: "",
        ...initial,
        ...overrides,
      });
    },
    [initial]
  );

  useEffect(() => {
    if (!enabled) return;
    const { from, to } = merged;
    if (from && to && to < from) {
      setError("Stay end date cannot be earlier than the start date.");
      setLoading(false);
      return;
    }

    const params = new URLSearchParams();
    Object.entries(merged).forEach(([k, v]) => {
      if (v !== undefined && v !== null && String(v).trim() !== "") {
        params.set(k, String(v).trim());
      }
    });

    const countQuery = params.toString();
    params.set("limit", String(pageSize));
    params.set("offset", String(offset));

    const ac = new AbortController();
    let active = true;
    setLoading(true);
    setError("");

    Promise.all([
      call(`/operations/folios?${params.toString()}`, { signal: ac.signal }),
      call(`/operations/folios-count${countQuery ? `?${countQuery}` : ""}`, { signal: ac.signal }),
    ])
      .then(([list, countRows]) => {
        if (!active) return;
        setRows(Array.isArray(list) ? list : []);
        const countVal = Number(countRows?.[0]?.total);
        setTotal(Number.isFinite(countVal) ? countVal : Array.isArray(list) ? list.length : 0);
        setError("");
      })
      .catch((e) => {
        if (!active || ac.signal.aborted) return;
        setError(e.message || "Could not load historical records.");
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
      ac.abort();
    };
  }, [call, serialized]);

  return {
    filters,
    updateFilter,
    resetFilters,
    offset,
    setOffset,
    pageSize,
    rows,
    total,
    loading,
    error,
    reload: () => setVersion((v) => v + 1),
  };
}
