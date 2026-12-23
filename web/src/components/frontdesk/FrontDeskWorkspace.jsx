import { useEffect, useRef, useState } from "react";
import { motion } from "motion/react";
import { AlertCircle, CalendarDays, List, RefreshCw } from "lucide-react";
import { label } from "../../services/apiClient.js";
import { useSnapshot } from "../../hooks/useSnapshot.js";
import { useBill } from "../../hooks/useBill.js";
import { DataState } from "../workspace/Panel.jsx";
import { Feedback } from "../staff/WorkspaceUI.jsx";
import { ArchiveFilters, BookingFilters } from "./FrontDeskFilters.jsx";
import { ArrivalDesk } from "./ArrivalDesk.jsx";
import { BookingDetails } from "./BookingDetails.jsx";
import { DepartureDesk } from "./DepartureDesk.jsx";
import { GuestDirectory } from "./GuestDirectory.jsx";
import { ReservationLedger } from "./ReservationLedger.jsx";
import { ReservationCalendar, useCalendarRange } from "./ReservationCalendar.jsx";
import { StayArchive } from "./StayArchive.jsx";
import { pickWithArrows } from "./parts.jsx";

const VIEWS = { reservations: ReservationLedger, arrivals: ArrivalDesk, inhouse: GuestDirectory, departures: DepartureDesk };
const byText = (a, b) => String(a).localeCompare(String(b), undefined, { numeric: true });

/** Each view reads its list in the order that suits its work. */
function inOrder(tab, rows, roomOf) {
  if (tab === "arrivals") return [...rows].sort((a, b) => b.checkIn.localeCompare(a.checkIn));
  if (tab === "departures") {
    const paid = (b) => (b.paymentStatus === "PAID" ? 1 : 0);
    return [...rows].sort((a, b) => paid(a) - paid(b) || a.checkOut.localeCompare(b.checkOut));
  }
  if (tab === "inhouse") {
    return [...rows].sort((a, b) => {
      const x = roomOf(a);
      const y = roomOf(b);
      return (y?.floor ?? -Infinity) - (x?.floor ?? -Infinity) || byText(x?.roomNumber ?? "", y?.roomNumber ?? "");
    });
  }
  return rows;
}

function Tabs({ desk }) {
  const { tab, openTab, live, all, arrivalsList, inHouseList, departuresList } = desk;
  const known = live.rows && !live.partial;
  const list = useRef(null);
  // On a phone the tabs scroll sideways; keep the open one in sight.
  useEffect(() => {
    const on = list.current?.querySelector("[aria-selected='true']");
    if (on) list.current.scrollLeft = on.offsetLeft - 40;
  }, [tab]);
  return (
    <div ref={list} className="fd-tabs" role="tablist" aria-label="Front desk views" onKeyDown={pickWithArrows}>
      {[
        ["reservations", "All bookings", all.length],
        ["arrivals", "Arriving", arrivalsList.length],
        ["inhouse", "Staying now", inHouseList.length],
        ["departures", "Leaving", departuresList.length],
        ["history", "Past stays", all.filter((b) => b.bookingStatus === "CHECKED_OUT").length],
      ].map(([id, name, count]) => (
        <button
          key={id}
          type="button"
          role="tab"
          id={"fd-tab-" + id}
          data-pick={id}
          aria-selected={tab === id}
          aria-controls="fd-view"
          onClick={() => openTab(id)}
        >
          {name}
          {known && <span>{count}</span>}
          {tab === id && <motion.i layoutId="fd-tab-line" transition={{ duration: 0.22 }} aria-hidden="true" />}
        </button>
      ))}
    </div>
  );
}

/** The staff front desk: five lists and a calendar, each laid out for its own job. */
export function FrontDeskWorkspace({ desk }) {
  const { live, m, names, tab, openTab, viewMode, setViewMode, detail, history, pdfError, done, all } = desk;
  const rooms = useSnapshot("/rooms", true, true);
  const range = useCalendarRange(desk);
  const [stamp, setStamp] = useState(0);
  const [detailsId, setDetailsId] = useState(null);

  useEffect(() => setDetailsId(null), [tab]);
  // A check-in or check-out changes the room too.
  useEffect(() => {
    if (done) rooms.reload();
  }, [done]);

  const archive = tab === "history";
  const calendar = tab === "reservations" && viewMode === "calendar";
  const roomList = rooms.rows || names.rooms || [];
  const roomOf = (b) => roomList.find((r) => r.roomId === b.roomId);
  const rows = inOrder(tab, desk.rows, roomOf);
  const picked = rows.find((b) => b.bookingId === detail);
  const shown = picked || (calendar ? null : rows[0]);
  const details = detailsId && all.find((b) => b.bookingId === detailsId);
  const bill = useBill(archive ? null : details || shown, stamp);
  const missing = detail && live.rows && !live.partial && !archive && !all.some((b) => b.bookingId === detail);

  const view = {
    rows,
    shown,
    picked: Boolean(picked),
    filtered: Boolean(desk.query.trim() || (tab === "reservations" && (desk.from || desk.to || desk.statusFilter))),
    rooms: { ...rooms, rows: rooms.rows || names.rooms },
    roomOf,
    roomName: (b) => (roomOf(b) ? `Room ${roomOf(b).roomNumber}` : names.room(b.roomId)),
    roomType: (b) => (roomOf(b) ? label(roomOf(b).roomType).toLowerCase() : ""),
    bill,
    openDetails: setDetailsId,
  };

  function refresh() {
    if (archive) history.reload();
    live.reload();
    rooms.reload();
    setStamp((v) => v + 1);
  }

  // The details sheet makes way for the question or form it leads to.
  const fromSheet = {
    ...desk,
    action: (...args) => {
      setDetailsId(null);
      desk.action(...args);
    },
    startEdit: (b) => {
      setDetailsId(null);
      desk.startEdit(b);
    },
  };

  const View = VIEWS[tab];

  return (
    <div className="fd">
      <h1>Front desk</h1>
      <div className="fd-bar">
        <Tabs desk={desk} />
        <div className="fd-bar-end">
          <div className="fd-toggle" role="group" aria-label="Display mode">
            <button type="button" aria-pressed={!calendar} onClick={() => setViewMode("list")}>
              <List size={16} aria-hidden="true" /> List
            </button>
            <button
              type="button"
              aria-pressed={calendar}
              onClick={() => {
                if (tab !== "reservations") openTab("reservations");
                setViewMode("calendar");
              }}
            >
              <CalendarDays size={16} aria-hidden="true" /> Calendar
            </button>
          </div>
          <button type="button" className="gx-link fd-refresh" onClick={refresh}>
            <RefreshCw size={16} aria-hidden="true" /> Refresh
          </button>
        </div>
      </div>

      <div className="fd-tools">
        {archive ? <ArchiveFilters desk={desk} /> : <BookingFilters desk={desk} />}
      </div>

      {!desk.edit && <Feedback m={{ error: m.error, message: done }} />}
      {pdfError && (
        <div className="pms-banner error" role="alert">
          <AlertCircle size={16} aria-hidden="true" />
          <span>{pdfError}</span>
        </div>
      )}
      {missing && (
        <div className="pms-banner warn" role="status">
          <AlertCircle size={16} aria-hidden="true" />
          <span>Booking #{detail} could not be found.</span>
        </div>
      )}

      <motion.div
        key={calendar ? "calendar" : tab}
        id="fd-view"
        role="tabpanel"
        aria-labelledby={"fd-tab-" + tab}
        initial={{ opacity: 0 }}
        animate={{ opacity: 1 }}
        transition={{ duration: 0.2 }}
      >
        {archive ? (
          <StayArchive desk={desk} />
        ) : (
          <>
            {(!live.rows || live.partial) && <DataState data={live} what="bookings" lines={6} />}
            {live.rows && (calendar ? <ReservationCalendar desk={desk} view={view} range={range} /> : <View desk={desk} view={view} />)}
          </>
        )}
      </motion.div>

      {details && (
        <div className="fd-dialogs">
          <BookingDetails desk={fromSheet} booking={details} room={roomOf(details)} bill={bill} onClose={() => setDetailsId(null)} />
        </div>
      )}
    </div>
  );
}
