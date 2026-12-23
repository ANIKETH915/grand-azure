import { AnimatePresence, motion } from "motion/react";
import { Link } from "react-router-dom";
import { Archive, Download, FileText, ReceiptText } from "lucide-react";
import { money, label } from "../../services/apiClient.js";
import { formatDate, formatStay, nightsText } from "../../utils/displayDate.js";
import { formatTime } from "../../utils/auditTime.js";
import { HistoryPager, SampleBadge } from "../staff/WorkspaceUI.jsx";
import { DataState } from "../workspace/Panel.jsx";
import { BookingChip, DetailPane, Empty, Facts, folioAsBooking, guestsText, Paper, PaymentChip, pickWithArrows } from "./parts.jsx";

const invoiceName = (f) => f.invoice_number || `GA-${String(f.invoice_id).padStart(8, "0")}`;
const total = (f) => money(Number(f.invoice_total ?? f.total_amount));
const monthOf = (d) =>
  new Intl.DateTimeFormat("en-IN", { month: "long", year: "numeric", timeZone: "UTC" }).format(new Date(d + "T00:00:00Z"));

/** Past stays: a dated line through the hotel's records, newest first. */
export function StayArchive({ desk }) {
  const { history, historyDetail, setHistoryDetail, setInvoiceModal, downloadInvoicePdf, today } = desk;
  const rows = [...(history.rows || [])].sort((a, b) => String(b.check_out).localeCompare(String(a.check_out)));
  const picked = rows.find((f) => f.booking_id === historyDetail?.booking_id);
  const shown = picked || rows[0];

  if (history.error || history.rows === null) {
    return <DataState data={{ rows: null, error: history.error, reload: history.reload }} what="past stays" lines={5} />;
  }
  if (!rows.length) return <Empty icon={Archive} title="No stays match. Try a different name, status or date." />;

  const months = [...new Set(rows.map((f) => String(f.check_out).slice(0, 7)))];

  return (
    <div className={"fd-split" + (history.loading ? " is-busy" : "")} aria-busy={history.loading}>
      <section aria-label="Past stays">
        <div className="fd-archive fd-scroll" onKeyDown={pickWithArrows}>
          {months.map((month) => (
            <div key={month} className="fd-month">
              <h3>{monthOf(month + "-01")}</h3>
              <ul>
                {rows
                  .filter((f) => String(f.check_out).startsWith(month))
                  .map((f) => {
                    const on = f === shown;
                    return (
                      <li key={f.booking_id} className={on ? "is-on" : ""}>
                        <button
                          type="button"
                          data-pick={f.booking_id}
                          className={"fd-record" + (on ? " is-on" : "")}
                          aria-expanded={on}
                          onClick={() => setHistoryDetail(f)}
                        >
                          <strong>{f.guest}</strong>
                          <span className="fd-entry-ref">#{f.booking_id}</span>
                          <span className="fd-entry-sub">
                            Room {f.room_number}, {label(f.room_type).toLowerCase()}
                          </span>
                          <span className="fd-entry-date">{formatStay(f.check_in, f.check_out)}</span>
                        </button>
                        <AnimatePresence initial={false}>
                          {on && (
                            <motion.div
                              className="fd-record-more"
                              initial={{ height: 0, opacity: 0 }}
                              animate={{ height: "auto", opacity: 1 }}
                              exit={{ height: 0, opacity: 0 }}
                              transition={{ duration: 0.2 }}
                            >
                              <div className="fd-chips">
                                <BookingChip booking={folioAsBooking(f)} today={today} />
                                <PaymentChip status={f.payment_status} />
                                <SampleBadge kind="bookings" id={f.booking_id} />
                                {f.invoice_id && (
                                  <button type="button" className="gx-link" onClick={() => setInvoiceModal(f)}>
                                    Invoice {invoiceName(f)}
                                  </button>
                                )}
                              </div>
                            </motion.div>
                          )}
                        </AnimatePresence>
                      </li>
                    );
                  })}
              </ul>
            </div>
          ))}
        </div>
        <HistoryPager history={history} noun="stays" />
      </section>

      <DetailPane open={Boolean(picked)} name="Selected stay" stamp={shown.booking_id} onClose={() => setHistoryDetail(null)}>
        <Paper
          className="is-archive"
          title={shown.guest}
          reference={`Booking #${shown.booking_id}`}
          note={`Room ${shown.room_number}, ${label(shown.room_type).toLowerCase()}`}
        >
          <div className="fd-paper-top">
            <div>
              <b>{shown.invoice_id ? "Invoice total" : "Room total"}</b>
              <small>{nightsText(shown.check_in, shown.check_out)}</small>
            </div>
            <b className="fd-amount">{total(shown)}</b>
          </div>
          <div className="fd-chips">
            <BookingChip booking={folioAsBooking(shown)} today={today} />
            <PaymentChip status={shown.payment_status} />
          </div>
          <Facts
            rows={[
              ["Arrived", formatDate(shown.check_in)],
              ["Left", formatDate(shown.check_out)],
              ["Guests", guestsText(shown.guest_count)],
              ["Phone", shown.guest_phone || "Not given"],
              ["Rate per night", money(Number(shown.nightly_rate))],
              shown.invoice_id && ["Room total", money(Number(shown.total_amount))],
              shown.invoice_id && ["Invoice", invoiceName(shown)],
              shown.invoice_id && ["Issued", shown.issued_at ? formatTime(shown.issued_at) : "See invoice"],
            ]}
          />
          <div className="fd-actions">
            <div className="fd-actions-main">
              {shown.invoice_id && (
                <>
                  <button type="button" className="gx-btn gx-gold" onClick={() => setInvoiceModal(shown)}>
                    <FileText size={16} aria-hidden="true" /> View invoice
                  </button>
                  <button type="button" className="gx-btn gx-outline" onClick={() => downloadInvoicePdf(shown.booking_id)}>
                    <Download size={16} aria-hidden="true" /> Download PDF
                  </button>
                </>
              )}
              <Link to={"/staff/billing?booking=" + shown.booking_id} className="gx-btn gx-outline">
                <ReceiptText size={16} aria-hidden="true" /> Open bill
              </Link>
            </div>
          </div>
        </Paper>
      </DetailPane>
    </div>
  );
}
