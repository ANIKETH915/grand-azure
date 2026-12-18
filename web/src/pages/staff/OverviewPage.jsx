import { Link } from "react-router-dom";
import { RefreshCw, CalendarPlus, DoorOpen, UsersRound, BedDouble, ArrowRight, LogIn, LogOut, Home } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { money, label } from "../../services/apiClient.js";
import { hotelToday, nextDay } from "../../utils/stay.js";
import { reception, inventory, allowed, roomStates } from "../../components/staff/workspaceConstants.js";
import { formatDate } from "../../utils/displayDate.js";
import { Head, Status, Table, SnapshotNote, Metric, RoomMetrics, SampleBadge } from "../../components/staff/WorkspaceUI.jsx";
import { useSnapshot, useNames } from "../../hooks/useSnapshot.js";

export function Overview() {
  const { account } = useSession();
  const receive = allowed(reception, account);
  const canRooms = allowed(inventory, account);
  const rooms = useSnapshot("/rooms", canRooms, true);
  const bookings = useSnapshot("/bookings", receive, true);
  const names = useNames(receive);
  const today = hotelToday();
  const b = bookings.rows || [];
  const arrivals = b.filter((x) => x.bookingStatus === "CONFIRMED" && x.checkIn === today);
  const departures = b.filter((x) => x.bookingStatus === "CHECKED_IN" && x.checkOut <= today);
  const inHouseCount = b.filter((x) => x.bookingStatus === "CHECKED_IN").length;
  const upcoming = b
    .filter((x) => x.bookingStatus === "CONFIRMED" && x.checkIn >= today)
    .sort((a, c) => a.checkIn.localeCompare(c.checkIn))
    .slice(0, 6);

  const days = [today];
  for (let i = 1; i < 7; i++) days.push(nextDay(days[i - 1]));
  const schedule = days.map((day) => ({
    day,
    in: b.filter((x) => x.bookingStatus === "CONFIRMED" && x.checkIn === day).length,
    out: b.filter((x) => ["CONFIRMED", "CHECKED_IN"].includes(x.bookingStatus) && x.checkOut === day).length,
  }));
  const max = Math.max(1, ...schedule.flatMap((d) => [d.in, d.out]));

  const chartW = 540;
  const chartH = 190;
  const padL = 32;
  const padR = 14;
  const padT = 16;
  const padB = 38;
  const plotW = chartW - padL - padR;
  const plotH = chartH - padT - padB;
  const step = plotW / schedule.length;
  const barW = 16;

  return (
    <>
      <Head
        title={account.role === "ADMIN" ? "Admin Dashboard" : "Staff Dashboard"}
        actions={
          <>
            {receive && (
              <>
                <Link className="gx-btn gx-gold" to="/staff/front-desk?new=1">
                  <CalendarPlus size={15} aria-hidden="true" /> New reservation
                </Link>
                <Link className="gx-btn gx-outline" to="/staff/front-desk">
                  <DoorOpen size={15} aria-hidden="true" /> Front desk
                </Link>
                <Link className="gx-btn gx-outline" to="/staff/guests">
                  <UsersRound size={15} aria-hidden="true" /> Guests
                </Link>
              </>
            )}
            {canRooms && (
              <Link className="gx-btn gx-outline" to="/staff/rooms">
                <BedDouble size={15} aria-hidden="true" /> Rooms
              </Link>
            )}
            {canRooms && (
              <button
                type="button"
                className="gx-btn gx-outline"
                onClick={() => {
                  rooms.reload();
                  if (receive) bookings.reload();
                }}
              >
                <RefreshCw size={14} aria-hidden="true" /> Refresh
              </button>
            )}
          </>
        }
      >
        Welcome back, {account.fullName} · Operational date {formatDate(today)}
      </Head>

      {canRooms && (
        <>
          <SnapshotNote data={rooms} />
          <RoomMetrics rows={rooms.rows} partial={rooms.partial} />
        </>
      )}

      {receive && (
        <>
          <SnapshotNote data={bookings} />
          <div className="pms-metrics">
            <Metric
              name="Arrivals today"
              icon={LogIn}
              value={bookings.rows && !bookings.partial ? arrivals.length : "—"}
              detail="Confirmed check-ins due"
            />
            <Metric
              name="Departures due"
              icon={LogOut}
              value={bookings.rows && !bookings.partial ? departures.length : "—"}
              detail="Checkouts scheduled today"
            />
            <Metric
              name="In-house stays"
              icon={Home}
              value={bookings.rows && !bookings.partial ? inHouseCount : "—"}
              detail="Currently checked-in guests"
            />
          </div>

          <div className="pms-dashboard-grid">
            <section className="pms-panel">
              <div className="pms-section-head">
                <div>
                  <h2>7-Day Arrivals &amp; Departures</h2>
                  <p>Scheduled room movement across the coming week</p>
                </div>
                <div className="pms-chart-legend" style={{ margin: 0 }}>
                  <span>
                    <i className="pms-dot arrivals" /> Arrivals
                  </span>
                  <span>
                    <i className="pms-dot departures" /> Departures
                  </span>
                </div>
              </div>

              {bookings.rows && !bookings.partial ? (
                <svg
                  className="pms-svg-chart"
                  viewBox={`0 0 ${chartW} ${chartH}`}
                  role="img"
                  aria-label="Upcoming arrivals and departures over 7 days"
                >
                  {(max <= 1 ? [0, 1] : [0, 0.5, 1]).map((t) => {
                    const y = padT + plotH * (1 - t);
                    return (
                      <g key={t}>
                        <line
                          x1={padL}
                          x2={chartW - padR}
                          y1={y}
                          y2={y}
                          stroke="currentColor"
                          strokeOpacity="0.12"
                          strokeDasharray={t === 0 ? undefined : "3 3"}
                        />
                        <text
                          x={padL - 8}
                          y={y + 4}
                          textAnchor="end"
                          fontSize="10.5"
                          fill="currentColor"
                          opacity="0.65"
                        >
                          {Math.round(max * t)}
                        </text>
                      </g>
                    );
                  })}
                  {schedule.map((d, i) => {
                    const cx = padL + step * i + step / 2;
                    const inH = (d.in / max) * plotH;
                    const outH = (d.out / max) * plotH;
                    return (
                      <g key={d.day}>
                        <rect
                          x={cx - barW - 2}
                          y={padT + plotH - inH}
                          width={barW}
                          height={Math.max(d.in > 0 ? 3 : 0, inH)}
                          rx="3"
                          fill="var(--brand)"
                        >
                          <title>{`${formatDate(d.day)}: ${d.in} arrivals`}</title>
                        </rect>
                        <rect
                          x={cx + 2}
                          y={padT + plotH - outH}
                          width={barW}
                          height={Math.max(d.out > 0 ? 3 : 0, outH)}
                          rx="3"
                          fill="#D4AF59"
                        >
                          <title>{`${formatDate(d.day)}: ${d.out} departures`}</title>
                        </rect>
                        <text
                          x={cx}
                          y={chartH - 20}
                          textAnchor="middle"
                          fontSize="11"
                          fontWeight="600"
                          fill="currentColor"
                          opacity="0.8"
                        >
                          {formatDate(d.day).slice(0, 5)}
                        </text>
                        <text
                          x={cx}
                          y={chartH - 5}
                          textAnchor="middle"
                          fontSize="10"
                          fill="currentColor"
                          opacity="0.58"
                        >
                          {d.in} / {d.out}
                        </text>
                      </g>
                    );
                  })}
                </svg>
              ) : (
                <p className="pms-note">Schedule unavailable until all records are loaded.</p>
              )}
            </section>

            <section className="pms-panel">
              <div className="pms-section-head">
                <div>
                  <h2>Room Readiness</h2>
                  <p>Live distribution across all rooms</p>
                </div>
              </div>
              {rooms.rows && !rooms.partial ? (
                roomStates.map((t) => {
                  const n = rooms.rows.filter((r) => r.status === t).length;
                  const pct = rooms.rows.length ? Math.round((n / rooms.rows.length) * 100) : 0;
                  return (
                    <div className="pms-breakdown" key={t}>
                      <span>{label(t)}</span>
                      <strong>
                        {n} <small style={{ color: "var(--muted)", fontWeight: 500 }}>({pct}%)</small>
                      </strong>
                      <div className="pms-track">
                        <div className={"pms-fill " + t.toLowerCase()} style={{ width: pct + "%" }} />
                      </div>
                    </div>
                  );
                })
              ) : (
                <p className="pms-note">Room status unavailable.</p>
              )}
            </section>
          </div>

          <section className="pms-panel">
            <div className="pms-section-head">
              <div>
                <h2>Upcoming Arrivals</h2>
                <p>Next confirmed reservations scheduled for arrival</p>
              </div>
              <Link className="gx-link" to="/staff/front-desk">
                All reservations <ArrowRight size={14} aria-hidden="true" />
              </Link>
            </div>
            {bookings.rows ? (
              <Table
                headers={["Reference", "Guest", "Room", "Arrival", "Total", "Status"]}
                rows={upcoming}
                emptyText="No upcoming arrivals scheduled."
                render={(r) => (
                  <tr key={r.bookingId}>
                    <td>
                      <strong>#{r.bookingId}</strong>
                      <div><SampleBadge kind="bookings" id={r.bookingId} /></div>
                    </td>
                    <td>{names.guest(r.customerId)}</td>
                    <td>{names.room(r.roomId)}</td>
                    <td>{formatDate(r.checkIn)}</td>
                    <td>{money(r.totalAmount)}</td>
                    <td>
                      <Status value={r.bookingStatus} />
                    </td>
                  </tr>
                )}
              />
            ) : (
              <p className="pms-loading">Loading reservations…</p>
            )}
          </section>
        </>
      )}
    </>
  );
}
