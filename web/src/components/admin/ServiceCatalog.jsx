import { useState } from "react";
import { ConciergeBell, Plus } from "lucide-react";
import { money } from "../../services/apiClient.js";
import { useKeyed } from "../../hooks/useBilling.js";
import { useSession } from "../../context/SessionContext.jsx";
import { Dialog } from "../ui/Dialog.jsx";
import { Feedback, Field, SampleBadge } from "../staff/WorkspaceUI.jsx";
import { StatusChip } from "../workspace/Panel.jsx";
import { ArchEmblem } from "../workspace/WorkspaceSidebar.jsx";
import { Empty } from "../frontdesk/parts.jsx";
import { Problem, Skeleton } from "../billing/parts.jsx";

function ServiceForm({ service, desk, onClose }) {
  return (
    <Dialog variant="sheet" title={service ? "Edit service" : "Add a service"} note={service?.name} busy={desk.busy} onClose={onClose}>
      <form
        onSubmit={async (e) => {
          e.preventDefault();
          const f = new FormData(e.currentTarget);
          const body = {
            ...(service && { id: String(service.id) }),
            name: f.get("name").trim(),
            category: f.get("category").trim(),
            price: f.get("price"),
            taxPct: f.get("taxPct"),
            active: String(f.get("active") === "on"),
          };
          if (await desk.run("service-save", body, service ? `${body.name} is changed.` : `${body.name} is added.`, "service-save")) onClose();
        }}
      >
        <Feedback m={{ error: desk.error }} />
        <Field title="Name">
          <input name="name" defaultValue={service?.name || ""} required maxLength={120} pattern=".*\S.*" title="Enter a name" />
        </Field>
        <Field title="Category">
          <input name="category" defaultValue={service?.category || ""} placeholder="Food, laundry, transport" required maxLength={60} pattern=".*\S.*" title="Enter a category" />
        </Field>
        <Field title="Price before tax (₹)">
          <input name="price" type="number" inputMode="decimal" step="0.01" min="0" defaultValue={service?.price ?? ""} required />
        </Field>
        <Field title="Tax (%)">
          <input name="taxPct" type="number" inputMode="decimal" step="0.01" min="0" max="100" defaultValue={service?.tax_pct ?? "0"} required />
        </Field>
        <label className="ad-check">
          <input name="active" type="checkbox" defaultChecked={service?.active ?? true} /> Can be added to bills
        </label>
        {service && <p className="rm-note">Charges already on a bill keep the price they were added at.</p>}
        <div className="ga-actions">
          <button className="gx-btn gx-gold" disabled={desk.busy}>
            {desk.busy ? "Saving…" : service ? "Save changes" : "Add service"}
          </button>
          <button type="button" className="gx-btn gx-outline" disabled={desk.busy} onClick={onClose}>
            Cancel
          </button>
        </div>
      </form>
    </Dialog>
  );
}

/** The hotel's price list, set out like a menu. */
export function ServiceCatalog({ desk, begin, stamp }) {
  const { call } = useSession();
  const { data, error, reload } = useKeyed("catalog", (signal) => call("/operations/catalog?limit=100", { signal }), stamp);
  const [form, setForm] = useState(null); // null, {} for a new one, or a service
  const groups = Object.entries(Object.groupBy?.(data || [], (s) => s.category) ?? (data || []).reduce((all, s) => ({ ...all, [s.category]: [...(all[s.category] || []), s] }), {}));
  const open = (service) => {
    begin();
    setForm({ service });
  };

  return (
    <article className="bl-paper ad-menu" aria-labelledby="ad-menu">
      <header>
        <ArchEmblem />
        <div>
          <h2 id="ad-menu">Services and prices</h2>
          <p>What the desk can add to a bill</p>
        </div>
        <button type="button" className="gx-btn gx-gold" onClick={() => open()}>
          <Plus size={17} aria-hidden="true" /> Add a service
        </button>
      </header>
      {error && <Problem onRetry={reload}>{error}</Problem>}
      {!data && !error && <Skeleton what="services" />}
      {data?.length === 0 && <Empty icon={ConciergeBell} title="No services yet. Add the first one, and the desk can charge for it." />}
      <div className="ad-menu-groups">
        {groups.map(([category, services]) => (
          <section key={category}>
            <h3>{category}</h3>
            <ul>
              {services.map((s) => (
                <li key={s.id} className={s.active ? undefined : "is-off"}>
                  <span>
                    <b>{s.name}</b> <SampleBadge kind="services" id={s.id} />
                    {!s.active && <StatusChip tone="plain">Switched off</StatusChip>}
                    <small>{Number(s.tax_pct)}% tax</small>
                  </span>
                  <i aria-hidden="true" />
                  <strong>{money(Number(s.price))}</strong>
                  <button type="button" className="gx-link" aria-label={"Edit " + s.name} onClick={() => open(s)}>
                    Edit
                  </button>
                </li>
              ))}
            </ul>
          </section>
        ))}
      </div>
      {data?.length === 100 && <p className="bl-quiet">Only the first 100 services are listed.</p>}
      {form && (
        <div className="fd-dialogs">
          <ServiceForm service={form.service} desk={desk} onClose={() => setForm(null)} />
        </div>
      )}
    </article>
  );
}
