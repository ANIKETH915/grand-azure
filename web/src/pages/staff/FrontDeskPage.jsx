import { useNavigate } from "react-router-dom";
import { AlertCircle, ArrowLeft } from "lucide-react";
import { nextDay } from "../../utils/stay.js";
import { Dialog } from "../../components/ui/Dialog.jsx";
import { ConfirmDialog, Feedback, Field, Head } from "../../components/staff/WorkspaceUI.jsx";
import { InvoicePreviewModal } from "../../components/staff/InvoicePreviewModal.jsx";
import { FrontDeskWorkspace } from "../../components/frontdesk/FrontDeskWorkspace.jsx";
import { useFrontDesk } from "../../hooks/useFrontDesk.js";
import { NewReservation } from "./NewReservationPage.jsx";

// The archive opens on finished stays; any other status is one choice away.
const PAST_STAYS = { status: "CHECKED_OUT" };

export function FrontDesk({ initialTab, initialNewBooking }) {
  const navigate = useNavigate();
  const desk = useFrontDesk({ initialTab, initialNewBooking, historyStart: PAST_STAYS });
  const { data, names, m, today, edit, editError, saveEdit, closeEdit, confirmState, setConfirmState, invoiceModal, setInvoiceModal } = desk;

  return (
    <>
      {desk.showNew ? (
        <>
          <button type="button" className="gx-link pms-back" onClick={desk.leaveWizard}>
            <ArrowLeft size={18} aria-hidden="true" /> Front desk
          </button>
          <Head title="New booking" />
          <NewReservation
            onClose={desk.leaveWizard}
            onCreated={() => {
              data.reload();
            }}
            onViewReservation={(booking) => {
              desk.clearFilters();
              navigate("/staff/front-desk?booking=" + booking.bookingId);
            }}
          />
        </>
      ) : (
        <FrontDeskWorkspace desk={desk} />
      )}

      <div className="fd-dialogs">
      {edit && (
        <Dialog
          variant="sheet"
          title="Change booking"
          note={`${names.guest(edit.customerId)}, room ${names.room(edit.roomId)}`}
          busy={m.busy}
          onClose={closeEdit}
        >
          <form key={edit.bookingId} onSubmit={saveEdit}>
            {editError && (
              <div className="pms-banner error" role="alert">
                <AlertCircle size={18} aria-hidden="true" />
                <span>{editError}</span>
              </div>
            )}
            <Feedback m={{ error: m.error }} />
            <Field title="Arrives">
              <input name="checkIn" type="date" min={today} defaultValue={edit.checkIn} required />
            </Field>
            <Field title="Leaves">
              <input name="checkOut" type="date" min={nextDay(today)} defaultValue={edit.checkOut} required />
            </Field>
            <Field title="Guests">
              <input name="guestCount" type="number" min="1" max="20" defaultValue={edit.guestCount} required />
            </Field>
            <div className="ga-actions">
              <button className="gx-btn gx-gold" disabled={m.busy}>
                {m.busy ? "Saving…" : "Save changes"}
              </button>
            </div>
          </form>
        </Dialog>
      )}

      <ConfirmDialog
        dialog={confirmState}
        busy={m.busy}
        onCancel={() => setConfirmState(null)}
        onConfirm={() => confirmState?.run?.()}
      />
      </div>

      {invoiceModal && (
        <InvoicePreviewModal
          bookingId={invoiceModal.booking_id}
          initialFolio={invoiceModal}
          onClose={() => setInvoiceModal(null)}
        />
      )}
    </>
  );
}
