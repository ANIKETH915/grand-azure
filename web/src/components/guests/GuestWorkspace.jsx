import { useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { useGuest, useGuestDirectory } from "../../hooks/useGuestDirectory.js";
import { Feedback } from "../staff/WorkspaceUI.jsx";
import { InvoicePreviewModal } from "../staff/InvoicePreviewModal.jsx";
import { GuestProfile } from "./GuestProfile.jsx";
import { GuestRegistrationForm } from "./GuestRegistrationForm.jsx";
import { GuestRegistry } from "./GuestRegistry.jsx";
import { profilePath } from "./parts.jsx";

/** The staff guests page. The address says which of its three views is open, so Back works between them. */
export function GuestWorkspace() {
  const { search, state, key } = useLocation();
  const navigate = useNavigate();
  const params = new URLSearchParams(search);
  const id = /^[1-9]\d{0,17}$/.test(params.get("guest") || "") ? Number(params.get("guest")) : null;
  const adding = params.get("add") === "1";
  const editing = params.get("edit") === "1";

  const dir = useGuestDirectory();
  const [last, setLast] = useState(null);
  const known = dir.rows?.find((g) => g.customerId === id) || (last?.customerId === id ? last : null);
  const found = useGuest(id, known);
  const [invoice, setInvoice] = useState(null);
  const view = adding ? "add" : id && editing && found.guest ? "edit" : id ? "profile" : "registry";

  useEffect(() => {
    if (id) dir.pick(id);
  }, [id]);
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [view, id]);

  function saved(guest, stillHere) {
    setLast(guest);
    dir.saved(guest, !editing);
    if (!stillHere) return;
    navigate(editing ? profilePath(guest) : "/staff/guests", {
      replace: true,
      state: { done: editing ? "The details are saved." : `${guest.fullName} is added.` },
    });
  }

  // Reloading the page keeps its history entry; the message has been read by then.
  const [openedAt] = useState(key);
  const notice = <Feedback m={{ message: key === openedAt ? "" : state?.done }} />;

  return (
    <>
      <div className="fd gs">
        {view === "registry" && (
          <>
            {notice}
            <GuestRegistry dir={dir} />
          </>
        )}
        {view === "profile" && <GuestProfile found={found} notice={notice} onInvoice={setInvoice} />}
        {(view === "add" || view === "edit") && (
          <GuestRegistrationForm
            key={view + id}
            guest={view === "edit" ? found.guest : null}
            onSaved={saved}
            onCancel={() => navigate(view === "edit" ? profilePath(found.guest) : "/staff/guests", { replace: true })}
          />
        )}
      </div>
      {invoice && <InvoicePreviewModal bookingId={invoice.booking_id} initialFolio={invoice} onClose={() => setInvoice(null)} />}
    </>
  );
}
