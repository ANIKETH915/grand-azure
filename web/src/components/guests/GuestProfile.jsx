import { Link } from "react-router-dom";
import { motion } from "motion/react";
import { ArrowLeft, CalendarRange, PencilLine } from "lucide-react";
import { money, label } from "../../services/apiClient.js";
import { buildYearOptions, useFolioHistory } from "../../hooks/useFolioHistory.js";
import { formatStay, nightsText } from "../../utils/displayDate.js";
import { hotelToday } from "../../utils/stay.js";
import { bookingState, BookingChip, Empty, folioAsBooking, guestsText, PaymentChip } from "../frontdesk/parts.jsx";
import { DataState } from "../workspace/Panel.jsx";
import { HistoryPager, SampleBadge } from "../staff/WorkspaceUI.jsx";
import { bookRoomPath, CornerMotif, GuestContact, GuestMonogram } from "./parts.jsx";

const YEARS = buildYearOptions(12);

function Stay({ stay, today, onInvoice }) {
  const { key } = bookingState(folioAsBooking(stay), today);
  return (
    <li className={"is-" + key}>
      <h3>{formatStay(stay.check_in, stay.check_out)}</h3>
      <div className="gs-stay">
        <div>
          <strong>Room {stay.room_number}</strong>
          <span>{label(stay.room_type)}</span>
          <span>
            {nightsText(stay.check_in, stay.check_out)}, {guestsText(stay.guest_count)}
          </span>
        </div>
        <div className="gs-stay-end">
          <span className="fd-chips">
            <BookingChip booking={folioAsBooking(stay)} today={today} />
            {key !== "cancelled" && <PaymentChip status={stay.payment_status} />}
          </span>
          <span>
            {stay.invoice_id ? "Invoice" : "Room"} total <b>{money(Number(stay.invoice_total ?? stay.total_amount))}</b>
          </span>
        </div>
        <div className="gs-stay-links">
          <Link className="gx-link" to={"/staff/front-desk?booking=" + stay.booking_id}>
            Booking #{stay.booking_id}
          </Link>
          {stay.invoice_id && (
            <button type="button" className="gx-link" onClick={() => onInvoice(stay)}>
              View invoice
            </button>
          )}
        </div>
      </div>
    </li>
  );
}

/** Every stay the hotel has for this guest, newest first, along one gold line. */
function StayJourney({ guest, onInvoice }) {
  const history = useFolioHistory({ pageSize: 10, fixed: { customerId: guest.customerId } });
  const { filters, updateFilter, rows, total } = history;
  const today = hotelToday();
  const stays = [...(rows || [])].sort((a, b) => String(b.check_in).localeCompare(String(a.check_in)));
  const filtered = Boolean(filters.year || filters.status);

  return (
    <section className="gs-journey" aria-labelledby="gs-journey-title">
      <header>
        <h2 id="gs-journey-title">
          Stays{total !== null && !history.error && <small>{total}</small>}
        </h2>
        <div>
          <label className="fd-filter">
            <span>Year</span>
            <select value={filters.year} onChange={(e) => updateFilter({ year: e.target.value })}>
              <option value="">Any</option>
              {YEARS.map((y) => (
                <option key={y} value={String(y)}>
                  {y}
                </option>
              ))}
            </select>
          </label>
          <label className="fd-filter">
            <span>Status</span>
            <select value={filters.status} onChange={(e) => updateFilter({ status: e.target.value })}>
              <option value="">Any</option>
              <option value="CHECKED_OUT">Checked out</option>
              <option value="CONFIRMED">Confirmed</option>
              <option value="CHECKED_IN">Checked in</option>
              <option value="CANCELLED">Cancelled</option>
            </select>
          </label>
        </div>
      </header>
      {history.error || rows === null ? (
        <DataState data={{ rows: null, error: history.error, reload: history.reload }} what="stays" lines={4} />
      ) : !stays.length ? (
        <Empty icon={CalendarRange} title={filtered ? "No stays match. Try another year or status." : "No stays yet."} />
      ) : (
        <div className={history.loading ? "is-busy" : undefined} aria-busy={history.loading}>
          <ol className="gs-line">
            {stays.map((s) => (
              <Stay key={s.booking_id} stay={s} today={today} onInvoice={onInvoice} />
            ))}
          </ol>
          {total > history.pageSize && <HistoryPager history={history} noun="stays" />}
        </div>
      )}
    </section>
  );
}

/** A guest's own page: who they are, how to reach them, and their stays. */
export function GuestProfile({ found, notice, onInvoice }) {
  const { guest } = found;
  const back = (
    <Link className="gs-back" to="/staff/guests">
      <ArrowLeft size={17} aria-hidden="true" /> Guest registry
    </Link>
  );
  if (!guest) {
    return (
      <>
        {back}
        {found.loading || found.error ? (
          <DataState data={{ rows: null, error: found.error, reload: found.reload }} what="guest" lines={5} />
        ) : (
          <Empty title="This guest could not be found." />
        )}
      </>
    );
  }
  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ duration: 0.2 }}>
      <header className="gs-band">
        <CornerMotif />
        {back}
        <GuestMonogram name={guest.fullName} size="xl" />
        <div>
          <h1>{guest.fullName}</h1>
          <p>
            Guest #{guest.customerId} <SampleBadge kind="guests" id={guest.customerId} />
          </p>
        </div>
        <Link className="gx-btn gs-band-btn" to={bookRoomPath(guest)}>
          Book a room
        </Link>
      </header>
      {notice}
      <div className="gs-dossier">
        <section aria-labelledby="gs-contact-title">
          <header>
            <h2 id="gs-contact-title">Contact</h2>
            <Link className="gx-link" to={`/staff/guests?guest=${guest.customerId}&edit=1`}>
              <PencilLine size={16} aria-hidden="true" /> Edit details
            </Link>
          </header>
          <GuestContact guest={guest} />
        </section>
        <StayJourney key={guest.customerId} guest={guest} onInvoice={onInvoice} />
      </div>
    </motion.div>
  );
}
