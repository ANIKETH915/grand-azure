import { useEffect, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { useSession } from "../context/SessionContext.jsx";
import { hotelToday } from "../utils/stay.js";
import { formatDate, formatStay, nightsText } from "../utils/displayDate.js";
import { saveBlob } from "../utils/reportExport.js";
import { useMutation } from "./useMutation.js";
import { useSnapshot, useNames } from "./useSnapshot.js";
import { useFolioHistory, buildYearOptions } from "./useFolioHistory.js";

const TABS = ["reservations", "arrivals", "inhouse", "departures", "history"];
const years = buildYearOptions(12);

/** Front desk data, filters and booking rules. The pages built on it only decide how it looks. */
export function useFrontDesk({ initialTab = "reservations", initialNewBooking = false, historyStart }) {
  const { call } = useSession();
  const location = useLocation();
  const navigate = useNavigate();
  const data = useSnapshot("/bookings", true, true);
  const names = useNames();
  const m = useMutation();

  const urlParams = new URLSearchParams(location.search);
  const wantsNew = initialNewBooking || urlParams.get("new") === "1" || Boolean(urlParams.get("guest"));
  const requestedTab = urlParams.get("tab") || initialTab;

  const [tab, setTab] = useState(TABS.includes(requestedTab) ? requestedTab : "reservations");
  const [showNew, setShowNew] = useState(wantsNew);
  const [query, setQuery] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [viewMode, setViewMode] = useState("list");
  const [detail, setDetail] = useState(Number(urlParams.get("booking")) || null);
  const [edit, setEdit] = useState(null);
  const [editError, setEditError] = useState("");
  const [confirmState, setConfirmState] = useState(null);
  const [done, setDone] = useState("");
  const [pdfError, setPdfError] = useState("");
  const pdfLock = useRef(false);

  // Stay History server-side retrieval state
  const [histScope, setHistScope] = useState("all"); // 'all' | 'year' | 'range'
  const [showExactDates, setShowExactDates] = useState(false);
  const [historyDetail, setHistoryDetail] = useState(null);
  const [invoiceModal, setInvoiceModal] = useState(null);
  const history = useFolioHistory({ enabled: tab === "history", pageSize: 20, initial: historyStart });

  function clearFilters() {
    setQuery("");
    setStatusFilter("");
    setFrom("");
    setTo("");
  }

  // The address decides what is open, so sidebar links, search and Back all behave.
  useEffect(() => {
    const p = new URLSearchParams(location.search);
    const booking = Number(p.get("booking")) || null;
    const find = location.state?.q;
    setDone("");
    setShowNew(initialNewBooking || p.get("new") === "1" || Boolean(p.get("guest")));
    if (TABS.includes(p.get("tab"))) setTab(p.get("tab"));
    else if (booking || find) setTab("reservations");
    if (booking) setDetail(booking);
    if (find) {
      clearFilters();
      setQuery(find);
      setViewMode("list");
    }
  }, [location.key, initialNewBooking]);

  function openTab(id) {
    setTab(id);
    setDetail(null);
    setHistoryDetail(null);
    setEdit(null);
    setDone("");
  }

  const today = hotelToday();
  // While a refresh is on its way the last list stays on screen.
  const kept = useRef(null);
  if (data.rows) kept.current = data.rows;
  const live = { ...data, rows: data.rows ?? (data.error ? null : kept.current) };
  const all = live.rows || [];

  const arrivalsList = all.filter((b) => b.bookingStatus === "CONFIRMED" && b.checkIn <= today);
  const inHouseList = all.filter((b) => b.bookingStatus === "CHECKED_IN");
  const departuresList = all.filter((b) => b.bookingStatus === "CHECKED_IN" && b.checkOut <= today);

  const tabBase = { arrivals: arrivalsList, inhouse: inHouseList, departures: departuresList }[tab] || all;
  const rows = tabBase.filter((b) => {
    if (tab === "reservations") {
      if (statusFilter && b.bookingStatus !== statusFilter) return false;
      if (from && b.checkIn < from) return false;
      if (to && b.checkIn > to) return false;
    }
    if (!query.trim()) return true;
    return [b.bookingId, names.guest(b.customerId), names.room(b.roomId)].some((x) =>
      String(x).toLowerCase().includes(query.trim().toLowerCase())
    );
  });

  function action(b, verb) {
    const who = names.guest(b.customerId);
    const room = names.room(b.roomId);
    const copy = {
      cancel: {
        title: `Cancel ${who}'s booking?`,
        message: `Room ${room} will be free for other guests on ${formatStay(b.checkIn, b.checkOut)}. This can't be undone.`,
        confirmLabel: "Cancel booking",
        danger: true,
        done: `${who}'s booking is cancelled.`,
      },
      "check-in": {
        title: `Check in ${who}?`,
        message:
          `Room ${room}, ${nightsText(b.checkIn, b.checkOut)}, leaving ${formatDate(b.checkOut)}.` +
          (b.checkIn < today ? ` This guest was due ${formatDate(b.checkIn)}. The booked dates and price stay as they are.` : ""),
        confirmLabel: "Check in",
        done: `${who} is checked in to room ${room}.`,
      },
      "check-out": {
        title: `Check out ${who}?`,
        message:
          `Room ${room} will go to housekeeping for cleaning.` +
          (b.checkOut > today ? ` This guest was booked until ${formatDate(b.checkOut)}. The room can be sold again from today.` : ""),
        confirmLabel: "Check out",
        done: `${who} is checked out. Room ${room} is waiting for cleaning.`,
      },
    }[verb];
    setDone("");
    setConfirmState({
      ...copy,
      run: () =>
        m.run("/bookings/" + b.bookingId + "/" + verb, { method: "POST" }, () => {
          data.reload();
          setDetail(null);
          setConfirmState(null);
          setDone(copy.done);
        }).then((saved) => {
          // On failure close the question so the error behind it can be read.
          if (!saved) setConfirmState(null);
        }),
    });
  }

  function startEdit(b) {
    m.clear();
    setDone("");
    setEdit(b);
  }

  function closeEdit() {
    setEdit(null);
    setEditError("");
  }

  function saveEdit(e) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    const checkIn = String(f.get("checkIn") || "");
    const checkOut = String(f.get("checkOut") || "");
    if (!checkIn || !checkOut || checkOut <= checkIn) {
      setEditError("Check-out date must be after the check-in date.");
      return;
    }
    setEditError("");
    m.run(
      "/bookings/" + edit.bookingId,
      {
        method: "PUT",
        body: {
          checkIn,
          checkOut,
          guestCount: Number(f.get("guestCount")),
        },
      },
      () => {
        setEdit(null);
        setDone("The booking is changed.");
        data.reload();
      }
    );
  }

  async function downloadInvoicePdf(bookingId) {
    if (pdfLock.current) return;
    pdfLock.current = true;
    setPdfError("");
    try {
      const res = await call(`/operations/invoice/${encodeURIComponent(bookingId)}`);
      const bytes = Uint8Array.from(atob(res.pdf), (c) => c.charCodeAt(0));
      saveBlob(new Blob([bytes], { type: "application/pdf" }), res.filename);
    } catch (e) {
      setPdfError(e.message || "Unable to download the invoice PDF.");
    } finally {
      pdfLock.current = false;
    }
  }

  function changeScope(next) {
    setHistScope(next);
    if (next === "all") {
      history.updateFilter({ year: "", from: "", to: "" });
    } else if (next === "year") {
      history.updateFilter({ year: String(years[1] || today.slice(0, 4)), from: "", to: "" });
    } else {
      history.updateFilter({ year: "" });
    }
  }

  function resetHistory() {
    setHistScope("all");
    setShowExactDates(false);
    setHistoryDetail(null);
    history.resetFilters();
  }

  return {
    data, live, names, m, today, all, rows, done,
    arrivalsList, inHouseList, departuresList,
    tab, openTab, viewMode, setViewMode,
    query, setQuery, statusFilter, setStatusFilter, from, setFrom, to, setTo, clearFilters,
    detail, setDetail, edit, startEdit, closeEdit, editError, saveEdit,
    confirmState, setConfirmState, action,
    history, histScope, changeScope, resetHistory, years, showExactDates, setShowExactDates,
    historyDetail, setHistoryDetail, invoiceModal, setInvoiceModal, pdfError, downloadInvoicePdf,
    showNew, leaveWizard: () => navigate("/staff/front-desk"),
    // What the hotel's rules allow for a booking today.
    canModify: (b) => b.bookingStatus === "CONFIRMED" && b.paymentStatus === "PENDING" && b.checkIn >= today,
    canCancel: (b) => b.bookingStatus === "CONFIRMED" && ["PENDING", "REFUNDED"].includes(b.paymentStatus),
    canCheckIn: (b) => b.bookingStatus === "CONFIRMED" && b.checkIn <= today && b.checkOut > today,
    // Before the booked date a guest can leave only once the early departure is invoiced.
    canCheckOut: (b, bill) => b.bookingStatus === "CHECKED_IN" && (b.checkOut <= today || bill?.status === "ISSUED"),
  };
}
