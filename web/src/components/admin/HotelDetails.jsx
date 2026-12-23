import { useState } from "react";
import { useSession } from "../../context/SessionContext.jsx";
import { useBillingAction, useKeyed } from "../../hooks/useBilling.js";
import { money } from "../../services/apiClient.js";
import { ConfirmDialog, Feedback, Field } from "../staff/WorkspaceUI.jsx";
import { ArchEmblem } from "../workspace/WorkspaceSidebar.jsx";
import { Problem, Skeleton } from "../billing/parts.jsx";

const KEYS = {
  hotelName: "hotel_name",
  hotelAddress: "hotel_address",
  taxId: "hotel_tax_id",
  roomTaxPct: "room_tax_pct",
  checkInTime: "check_in_time",
  checkOutTime: "check_out_time",
};
const DEFAULTS = { hotelName: "", hotelAddress: "", taxId: "", roomTaxPct: "", checkInTime: "14:00", checkOutTime: "11:00" };

function DetailsForm({ saved, action, onAsk }) {
  const [form, setForm] = useState(saved);
  const bind = (key) => ({ value: form[key], onChange: (e) => setForm((old) => ({ ...old, [key]: e.target.value })) });
  const changed = Object.keys(KEYS).some((k) => form[k] !== saved[k]);
  const tax = Number(form.roomTaxPct) || 0;
  return (
    <div className="ad-hotel">
      <form
        className="ws-panel"
        onSubmit={(e) => {
          e.preventDefault();
          onAsk(Object.fromEntries(Object.entries(form).map(([k, v]) => [k, v.trim()])));
        }}
      >
        <fieldset>
          <legend>Hotel</legend>
          <Field title="Hotel name">
            <input required maxLength={120} pattern=".*\S.*" title="Enter the hotel's name" {...bind("hotelName")} />
          </Field>
          <Field title="Address">
            <input required maxLength={255} pattern=".*\S.*" title="Enter the hotel's address" {...bind("hotelAddress")} />
          </Field>
        </fieldset>
        <fieldset>
          <legend>Tax</legend>
          <Field title="Tax number (optional)">
            <input maxLength={40} {...bind("taxId")} />
          </Field>
          <Field title="Room tax (%)">
            <input type="number" inputMode="decimal" min="0" max="100" step="0.01" required {...bind("roomTaxPct")} />
          </Field>
        </fieldset>
        <fieldset>
          <legend>Arrival and departure</legend>
          <Field title="Guests arrive from">
            <input type="time" required {...bind("checkInTime")} />
          </Field>
          <Field title="Guests leave by">
            <input type="time" required {...bind("checkOutTime")} />
          </Field>
        </fieldset>
        <div className="ga-actions">
          <button className="gx-btn gx-gold" disabled={action.busy || !changed}>
            {action.busy ? "Saving…" : "Save details"}
          </button>
          {changed && (
            <button type="button" className="gx-btn gx-outline" disabled={action.busy} onClick={() => setForm(saved)}>
              Undo changes
            </button>
          )}
        </div>
      </form>

      <aside aria-label="How it looks on an invoice">
        <h2>On the invoice</h2>
        <div className="ad-letterhead">
          <ArchEmblem />
          <strong>{form.hotelName || "Hotel name"}</strong>
          <p>{form.hotelAddress || "No address yet"}</p>
          {form.taxId && <p>Tax number {form.taxId}</p>}
          <hr />
          <dl>
            <div>
              <dt>A room at {money(1000)}</dt>
              <dd>{money(1000)}</dd>
            </div>
            <div>
              <dt>Room tax, {tax}%</dt>
              <dd>{money(tax * 10)}</dd>
            </div>
            <div>
              <dt>Guest pays</dt>
              <dd>{money(1000 + tax * 10)}</dd>
            </div>
          </dl>
        </div>
        <p className="ws-hint">An example. Invoices already issued never change.</p>
      </aside>
    </div>
  );
}

export function HotelDetails() {
  const { call } = useSession();
  const [stamp, setStamp] = useState(0);
  const [ask, setAsk] = useState(null);
  const { data, error, reload } = useKeyed("settings", (signal) => call("/operations/settings", { signal }), stamp);
  const action = useBillingAction(() => setStamp((n) => n + 1));
  const stored = Object.fromEntries((data || []).map((r) => [r.setting_key, r.setting_value ?? ""]));
  const saved = Object.fromEntries(Object.entries(KEYS).map(([k, row]) => [k, String(stored[row] ?? DEFAULTS[k])]));
  return (
    <div className="fd rm bl ad">
      <h1>Hotel details</h1>
      <p className="ad-lead">Printed on every new invoice.</p>
      <Feedback m={{ error: action.error, message: action.notice }} />
      {!data && (error ? <Problem onRetry={reload}>{error}</Problem> : <Skeleton what="hotel details" lines={6} />)}
      {data && (
        <DetailsForm
          key={JSON.stringify(saved)}
          saved={saved}
          action={action}
          onAsk={(body) => {
            action.begin();
            setAsk(body);
          }}
        />
      )}
      <div className="fd-dialogs">
        <ConfirmDialog
          dialog={ask && { title: "Save these details?", message: "New bills will use them. A bill that is already open keeps the room tax it started with.", confirmLabel: "Save details" }}
          busy={action.busy}
          onCancel={() => setAsk(null)}
          onConfirm={() => action.post("settings-save", ask, "Hotel details saved.").then(() => setAsk(null))}
        />
      </div>
    </div>
  );
}
