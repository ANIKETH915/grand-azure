import { useEffect, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { motion } from "motion/react";
import { RefreshCw } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { money } from "../../services/apiClient.js";
import { hotelToday } from "../../utils/stay.js";
import { bytesOf } from "../../utils/invoicePages.js";
import { useFolioHistory } from "../../hooks/useFolioHistory.js";
import { useBillingAction, useFolio } from "../../hooks/useBilling.js";
import { Dialog } from "../ui/Dialog.jsx";
import { ConfirmDialog, Feedback, Field } from "../staff/WorkspaceUI.jsx";
import { pickWithArrows } from "../frontdesk/parts.jsx";
import { BillLedger } from "./BillLedger.jsx";
import { BillPicker, GuestFolio } from "./GuestFolio.jsx";
import { InvoiceStudio, savePdf } from "./InvoiceStudio.jsx";
import { ServiceCatalog } from "../admin/ServiceCatalog.jsx";
import { DiscountDialog, RefundDialog } from "../admin/MoneyDialogs.jsx";
import { Problem, Skeleton } from "./parts.jsx";

const TABS = [
  ["bills", "All bills", "/staff/billing"],
  ["bill", "Open a bill", "/staff/billing?view=bill"],
  ["invoices", "Invoices", "/staff/billing?view=invoices"],
];
const SERVICES = ["services", "Services and prices", "/staff/billing?view=services"];
const INVOICED = { invoicedOnly: "true" };

/** Adds a service from the hotel's own list. The price and tax are the server's. */
function ChargeDialog({ id, desk, onClose }) {
  const { call } = useSession();
  const [again, setAgain] = useState(0);
  const [services, setServices] = useState({ rows: null, error: "" });
  useEffect(() => {
    const c = new AbortController();
    setServices({ rows: null, error: "" });
    call("/operations/catalog?limit=100", { signal: c.signal })
      .then((rows) => setServices({ rows: rows.filter((s) => s.active), error: "" }))
      .catch((e) => !c.signal.aborted && setServices({ rows: null, error: e.message }));
    return () => c.abort();
  }, [call, again]);

  return (
    <Dialog variant="sheet" title="Add a charge" note={"Booking #" + id} busy={desk.busy} onClose={onClose}>
      {services.error && <Problem onRetry={() => setAgain((n) => n + 1)}>{services.error}</Problem>}
      {!services.rows && !services.error && <Skeleton what="services" lines={3} />}
      {services.rows?.length === 0 && <p>No services can be added yet. An administrator sets them up.</p>}
      {services.rows?.length > 0 && (
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            const f = new FormData(e.currentTarget);
            if (await desk.run("charge", { bookingId: id, serviceId: f.get("serviceId"), quantity: f.get("quantity") }, "Charge added.", "charge")) onClose();
          }}
        >
          <Feedback m={{ error: desk.error }} />
          <Field title="What for?">
            <select name="serviceId" required defaultValue="">
              <option value="">Choose…</option>
              {services.rows.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}, {money(Number(s.price))} + {Number(s.tax_pct)}% tax
                </option>
              ))}
            </select>
          </Field>
          <Field title="How many?">
            <input name="quantity" type="number" inputMode="numeric" min="1" max="1000" step="1" defaultValue="1" required />
          </Field>
          <div className="ga-actions">
            <button className="gx-btn gx-gold" disabled={desk.busy}>
              {desk.busy ? "Adding…" : "Add to bill"}
            </button>
            <button type="button" className="gx-btn gx-outline" disabled={desk.busy} onClick={onClose}>
              Cancel
            </button>
          </div>
        </form>
      )}
    </Dialog>
  );
}

/** The billing page. Administrators can also give discounts, record refunds and set service prices. The address says which bill or view is open, so Back works between them. */
export function BillingDesk() {
  const { call, account } = useSession();
  const admin = account.role === "ADMIN";
  const { search } = useLocation();
  const navigate = useNavigate();
  const params = new URLSearchParams(search);
  const id = /^[1-9]\d{0,17}$/.test(params.get("booking") || "") ? params.get("booking") : "";
  const view = params.get("view");
  const tab = id || view === "bill" ? "bill" : view === "invoices" ? "invoices" : view === "services" && admin ? "services" : "bills";
  const today = hotelToday();

  const [stamp, setStamp] = useState(0);
  const bills = useFolioHistory({ enabled: tab === "bills", pageSize: 20 });
  const invoices = useFolioHistory({ enabled: tab === "invoices", pageSize: 20, fixed: INVOICED });
  const folio = useFolio(tab === "bill" ? id : "", stamp);
  const [pickedBill, setPickedBill] = useState(null);
  const [pickedInvoice, setPickedInvoice] = useState(null);
  const [openInvoiceNow, setOpenInvoiceNow] = useState(0);
  const [scope, setScope] = useState("all");
  const [question, setQuestion] = useState(null);
  const [charging, setCharging] = useState(false);
  const [money, setMoney] = useState(null); // { kind: "discount" | "refund", row }
  const [at, setAt] = useState("");
  const [saving, setSaving] = useState(false);
  const [pdfError, setPdfError] = useState("");
  const action = useBillingAction(() => setStamp((n) => n + 1));
  const tabs = useRef(null);
  const lastBill = useRef("");
  if (id) lastBill.current = id;

  // What was said about one bill must not stay on screen beside another.
  useEffect(() => {
    action.clear();
    setPdfError("");
    setQuestion(null);
    setCharging(false);
    setMoney(null);
    window.scrollTo(0, 0);
    const on = tabs.current.querySelector("[aria-selected='true']");
    tabs.current.scrollLeft = on.offsetLeft - 40;
  }, [tab, id]);

  const desk = {
    admin,
    busy: action.busy || saving,
    error: action.error,
    at,
    run: (name, body, done, where = "page") => {
      setAt(where);
      return action.post(name, body, done);
    },
    /** Money and invoices are always asked about once more before they are sent. */
    confirm: (q) => {
      // A payment that failed keeps its request number; anything else starts its own.
      if (!(action.error && at === q.action)) action.begin();
      setAt(q.action);
      setQuestion(q);
    },
  };

  async function download(bookingId) {
    if (saving) return;
    setSaving(true);
    setPdfError("");
    try {
      const { pdf, filename } = await call("/operations/invoice/" + encodeURIComponent(bookingId));
      savePdf({ bytes: bytesOf(pdf), filename });
    } catch (e) {
      setPdfError("The PDF could not be downloaded. " + e.message);
    } finally {
      setSaving(false);
    }
  }

  function refresh() {
    if (tab === "bills") bills.reload();
    if (tab === "invoices") invoices.reload();
    setStamp((n) => n + 1);
  }

  const openBill = (bookingId) => navigate("/staff/billing?booking=" + bookingId);
  /** Finds the invoice in the archive, so it is both listed and open. */
  function openInvoice(bookingId, number) {
    setScope("all");
    invoices.updateFilter({ q: number, year: "", from: "", to: "" });
    setPickedInvoice(Number(bookingId));
    setOpenInvoiceNow((n) => n + 1);
    navigate(TABS[2][2]);
  }
  function openTab([key, , path]) {
    if (key === tab) return;
    setOpenInvoiceNow(0);
    navigate(key === "bill" && lastBill.current ? "/staff/billing?booking=" + lastBill.current : path);
  }

  function askMoney(kind, row) {
    action.begin();
    setAt(kind);
    setMoney({ kind, row });
  }

  const inTerminal = desk.error && (["payment", "charge", "discount", "refund", "service-save"].includes(at));
  const refreshing = (tab === "bills" && bills.loading) || (tab === "invoices" && invoices.loading) || folio.loading;

  return (
    <div className="fd rm bl">
      <h1>Billing</h1>
      <div className="fd-bar">
        <div ref={tabs} className="fd-tabs" role="tablist" aria-label="Billing views" onKeyDown={pickWithArrows}>
          {(admin ? [...TABS, SERVICES] : TABS).map((t) => (
            <button key={t[0]} type="button" role="tab" id={"bl-tab-" + t[0]} data-pick={t[0]} aria-selected={tab === t[0]} aria-controls="bl-view" onClick={() => openTab(t)}>
              {t[1]}
              {tab === t[0] && <motion.i layoutId="bl-tab-line" transition={{ duration: 0.22 }} aria-hidden="true" />}
            </button>
          ))}
        </div>
        <div className="fd-bar-end">
          <button type="button" className="gx-link fd-refresh" disabled={refreshing || desk.busy} onClick={refresh}>
            <RefreshCw size={16} aria-hidden="true" className={refreshing ? "is-turning" : undefined} /> Refresh
          </button>
        </div>
      </div>

      <Feedback m={{ error: pdfError || (inTerminal ? "" : desk.error), message: action.notice }} />

      <motion.div key={tab + id} id="bl-view" role="tabpanel" aria-labelledby={"bl-tab-" + tab} initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ duration: 0.18 }}>
        {tab === "bills" && (
          <BillLedger
            history={bills}
            today={today}
            stamp={stamp}
            picked={pickedBill}
            setPicked={setPickedBill}
            onOpen={openBill}
            onInvoice={(f) => openInvoice(f.booking_id, f.invoice_number)}
          />
        )}
        {tab === "bill" && !id && <BillPicker today={today} onOpen={openBill} />}
        {tab === "bill" && id && (
          <GuestFolio
            id={id}
            state={folio}
            today={today}
            desk={desk}
            onLeave={() => {
              lastBill.current = "";
              navigate(TABS[1][2]);
            }}
            onInvoice={openInvoice}
            onDownload={download}
            onAddCharge={() => {
              action.begin();
              setAt("charge");
              setCharging(true);
            }}
            onDiscount={admin ? (bill) => askMoney("discount", bill) : undefined}
            onRefund={admin ? (payment) => askMoney("refund", payment) : undefined}
          />
        )}
        {tab === "services" && <ServiceCatalog desk={desk} begin={() => { action.begin(); setAt("service-save"); }} stamp={stamp} />}
        {tab === "invoices" && (
          <InvoiceStudio history={invoices} scope={scope} setScope={setScope} picked={pickedInvoice} setPicked={setPickedInvoice} onOpen={openBill} openNow={openInvoiceNow} />
        )}
      </motion.div>

      <div className="fd-dialogs">
        {charging && <ChargeDialog id={id} desk={desk} onClose={() => setCharging(false)} />}
        {money?.kind === "discount" && <DiscountDialog id={id} bill={money.row} desk={desk} onClose={() => setMoney(null)} />}
        {money?.kind === "refund" && <RefundDialog payment={money.row} desk={desk} onClose={() => setMoney(null)} />}
        <ConfirmDialog
          dialog={question}
          busy={action.busy}
          onCancel={() => setQuestion(null)}
          onConfirm={() => desk.run(question.action, question.body, question.done, question.action).then(() => setQuestion(null))}
        />
      </div>
    </div>
  );
}
