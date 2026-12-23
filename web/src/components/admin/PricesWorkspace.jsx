import { useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { motion } from "motion/react";
import { ArrowRight, CalendarRange, Plus, RefreshCw, Tags } from "lucide-react";
import { useBillingAction } from "../../hooks/useBilling.js";
import { useKeptRows } from "../../hooks/useHotelRooms.js";
import { label } from "../../services/apiClient.js";
import { formatDate, formatStay, weekday } from "../../utils/displayDate.js";
import { hotelToday, nextDay } from "../../utils/stay.js";
import { types } from "../staff/workspaceConstants.js";
import { ConfirmDialog, Feedback, Field } from "../staff/WorkspaceUI.jsx";
import { Dialog } from "../ui/Dialog.jsx";
import { DataState, StatusChip } from "../workspace/Panel.jsx";
import { DetailPane, Empty, Facts, pickWithArrows } from "../frontdesk/parts.jsx";
import { RoomPlaque, RoomSign, byText, useDrawer } from "../rooms/parts.jsx";
import { rupees } from "../billing/parts.jsx";

const TABS = [
  ["rooms", "Price suggestions", "/staff/prices"],
  ["rules", "Season rules", "/staff/prices?view=rules"],
];
const percent = (n) => `${Number(n) > 0 ? "+" : Number(n) < 0 ? "−" : ""}${Math.abs(Number(n))}%`;
const same = (r) => Number(r.price) === Number(r.recommended);

function PriceForm({ room, busy, onAsk }) {
  const [rate, setRate] = useState(String(room.recommended));
  return (
    <form
      className="ad-price-form"
      onSubmit={(e) => {
        e.preventDefault();
        onAsk(room, rate);
      }}
    >
      <Field title="New price per night (₹)">
        <input type="number" inputMode="decimal" step="0.01" min="0.01" max="9999999999.99" required value={rate} onChange={(e) => setRate(e.target.value)} />
      </Field>
      <button className="gx-btn gx-gold" disabled={busy || Number(rate) === Number(room.price)}>
        <Tags size={17} aria-hidden="true" /> Change price
      </button>
    </form>
  );
}

function Suggestions({ rooms, date, setDate, picked, setPicked, drawer, busy, onAsk }) {
  const today = hotelToday();
  const all = rooms.rows || [];
  const groups = [...types, ...new Set(all.map((r) => r.room_type).filter((t) => !types.includes(t)))]
    .map((type) => [type, all.filter((r) => r.room_type === type).sort((a, b) => byText(a.room_number, b.room_number))])
    .filter(([, list]) => list.length);
  const shown = all.find((r) => r.room_id === picked) || groups[0]?.[1][0];
  return (
    <>
      <div className="fd-tools">
        <div className="fd-filters">
          <label className="fd-filter">
            <span>Prices for</span>
            <input type="date" value={date} min={today} required onChange={(e) => e.target.value && setDate(e.target.value)} />
          </label>
          <span className="ws-hint">
            {weekday(date, "long")}. From how full each room type is, the weekend, and your season rules.
          </span>
        </div>
      </div>
      <DataState data={rooms} what="prices" lines={6} />
      {rooms.rows && !shown && <Empty icon={Tags} title="No rooms yet. Add rooms first, and suggested prices appear here." />}
      {shown && (
        <div className="fd-split rm-split">
          <div className="ad-prices" onKeyDown={pickWithArrows}>
            {groups.map(([type, list]) => (
              <section key={type} aria-label={label(type)}>
                <header>
                  <h2>{label(type)}</h2>
                  <span className="ad-full">
                    <i aria-hidden="true">
                      <em style={{ width: Math.min(100, Number(list[0].occupancy_pct)) + "%" }} />
                    </i>
                    {list[0].booked} of {list[0].inventory} booked
                  </span>
                </header>
                <ul>
                  {list.map((r) => (
                    <li key={r.room_id}>
                      <button
                        type="button"
                        data-pick={r.room_id}
                        className={"rm-row ad-price" + (r === shown ? " is-on" : "")}
                        aria-pressed={r === shown}
                        onClick={() => {
                          setPicked(r.room_id);
                          drawer.show();
                        }}
                      >
                        <RoomPlaque number={r.room_number} />
                        <span>
                          <small>Now</small>
                          {rupees(r.price)}
                        </span>
                        <ArrowRight size={16} aria-hidden="true" />
                        <span>
                          <small>Suggested</small>
                          <b>{rupees(r.recommended)}</b>
                        </span>
                        <StatusChip tone={same(r) ? "plain" : "warn"}>{same(r) ? "No change" : percent(r.adjustment_pct)}</StatusChip>
                      </button>
                    </li>
                  ))}
                </ul>
              </section>
            ))}
          </div>
          <DetailPane open={drawer.open} name={"Price of room " + shown.room_number} stamp={shown.room_id} onClose={drawer.close}>
            <article className="rm-doc">
              <RoomSign title={"Room " + shown.room_number} note={label(shown.room_type)} />
              <Facts
                className="rm-facts"
                rows={[
                  ["Price now", rupees(shown.price)],
                  ["How full", `${Number(shown.occupancy_pct)}% on ${formatDate(date)}`],
                  ["Suggested change", percent(shown.adjustment_pct)],
                  ["Suggested price", rupees(shown.recommended), "strong"],
                ]}
              />
              <PriceForm key={shown.room_id + ":" + shown.price + ":" + shown.recommended} room={shown} busy={busy} onAsk={onAsk} />
              <p className="rm-note">This changes the room's normal price, for every new booking. Bookings already made keep theirs.</p>
            </article>
          </DetailPane>
        </div>
      )}
    </>
  );
}

function RuleForm({ rule, action, onClose }) {
  const today = hotelToday();
  const [wrong, setWrong] = useState("");
  return (
    <Dialog variant="sheet" title={rule ? "Edit season rule" : "Add a season rule"} busy={action.busy} onClose={onClose}>
      <form
        onSubmit={async (e) => {
          e.preventDefault();
          const f = Object.fromEntries(new FormData(e.currentTarget));
          if (f.to < f.from) return setWrong("The last day must not be before the first.");
          if (Number(f.min) > Number(f.max)) return setWrong("The lowest price must not be above the highest.");
          setWrong("");
          const body = { ...(rule && { id: String(rule.id) }), ...f, active: String(f.active === "on") };
          if (await action.post("rule-save", body, rule ? "Rule changed." : "Rule added.")) onClose();
        }}
      >
        <Feedback m={{ error: wrong || action.error }} />
        <Field title="Room type">
          <select name="type" defaultValue={rule?.room_type || "DELUXE"}>
            {types.map((t) => (
              <option key={t} value={t}>
                {label(t)}
              </option>
            ))}
          </select>
        </Field>
        <Field title="From">
          <input name="from" type="date" required defaultValue={rule?.start_date || today} />
        </Field>
        <Field title="Until (last day)">
          <input name="to" type="date" required defaultValue={rule?.end_date || nextDay(today)} />
        </Field>
        <Field title="Raise or lower by (%)">
          <input name="adjustment" type="number" inputMode="decimal" step="0.01" min="-50" max="100" required defaultValue={rule?.adjustment ?? 10} />
        </Field>
        <Field title="Never suggest below (₹)">
          <input name="min" type="number" inputMode="decimal" step="0.01" min="0.01" required defaultValue={rule?.min_rate ?? ""} />
        </Field>
        <Field title="Never suggest above (₹)">
          <input name="max" type="number" inputMode="decimal" step="0.01" min="0.01" required defaultValue={rule?.max_rate ?? ""} />
        </Field>
        <label className="ad-check">
          <input name="active" type="checkbox" defaultChecked={rule?.active ?? true} /> In use
        </label>
        <div className="ga-actions">
          <button className="gx-btn gx-gold" disabled={action.busy}>
            {action.busy ? "Saving…" : rule ? "Save changes" : "Add rule"}
          </button>
          <button type="button" className="gx-btn gx-outline" disabled={action.busy} onClick={onClose}>
            Cancel
          </button>
        </div>
      </form>
    </Dialog>
  );
}

/** Rules as seasons: the ones running now first, then what is coming, then the past. */
function Seasons({ rules, onEdit }) {
  const today = hotelToday();
  const all = rules.rows || [];
  const groups = [
    ["Running now", all.filter((r) => r.start_date <= today && r.end_date >= today)],
    ["Coming up", all.filter((r) => r.start_date > today).sort((a, b) => a.start_date.localeCompare(b.start_date))],
    ["Over", all.filter((r) => r.end_date < today)],
  ].filter(([, list]) => list.length);
  return (
    <>
      <DataState data={rules} what="season rules" lines={4} />
      {rules.rows && !all.length && <Empty icon={CalendarRange} title="No season rules yet. Add one for a festival, a holiday or a quiet month." />}
      {groups.map(([title, list]) => (
        <section key={title} className="ad-seasons">
          <h2>{title}</h2>
          <ul>
            {list.map((r) => (
              <li key={r.id} className={r.active ? undefined : "is-off"}>
                <strong className={Number(r.adjustment) < 0 ? "is-down" : undefined}>{percent(r.adjustment)}</strong>
                <div>
                  <h3>{label(r.room_type)}</h3>
                  <p>{formatStay(r.start_date, r.end_date)}</p>
                  <p>
                    Between {rupees(r.min_rate)} and {rupees(r.max_rate)}
                  </p>
                </div>
                <div>
                  {!r.active && <StatusChip tone="plain">Not in use</StatusChip>}
                  <button type="button" className="gx-link" aria-label={`Edit the ${label(r.room_type)} rule, ${formatStay(r.start_date, r.end_date)}`} onClick={() => onEdit(r)}>
                    Edit
                  </button>
                </div>
              </li>
            ))}
          </ul>
        </section>
      ))}
      {all.length > 1 && <p className="bl-quiet">When two rules cover the same day and room type, the newest one is used.</p>}
    </>
  );
}

export function PricesWorkspace() {
  const { search } = useLocation();
  const navigate = useNavigate();
  const tab = new URLSearchParams(search).get("view") === "rules" ? "rules" : "rooms";
  const [date, setDate] = useState(hotelToday);
  const [picked, setPicked] = useState(null);
  const [ask, setAsk] = useState(null);
  const [form, setForm] = useState(null);
  const drawer = useDrawer();
  const rooms = useKeptRows("/operations/pricing?date=" + date, tab === "rooms");
  const rules = useKeptRows("/operations/rules", tab === "rules");
  const shown = tab === "rooms" ? rooms : rules;
  const action = useBillingAction(() => shown.reload());
  const edit = (rule) => {
    action.begin();
    setForm({ rule });
  };

  return (
    <div className="fd rm bl ad">
      <h1>Room prices</h1>
      <div className="fd-bar">
        <div className="fd-tabs" role="tablist" aria-label="Room prices" onKeyDown={pickWithArrows}>
          {TABS.map(([key, name, path]) => (
            <button key={key} type="button" role="tab" data-pick={key} aria-selected={tab === key} aria-controls="ad-view" onClick={() => { action.clear(); navigate(path); }}>
              {name}
              {tab === key && <motion.i layoutId="ad-tab-line" transition={{ duration: 0.22 }} aria-hidden="true" />}
            </button>
          ))}
        </div>
        <div className="fd-bar-end">
          {tab === "rules" && (
            <button type="button" className="gx-btn gx-gold is-small" onClick={() => edit()}>
              <Plus size={16} aria-hidden="true" /> Add rule
            </button>
          )}
          <button type="button" className="gx-link fd-refresh" disabled={shown.busy} onClick={shown.reload}>
            <RefreshCw size={16} aria-hidden="true" className={shown.busy ? "is-turning" : undefined} /> Refresh
          </button>
        </div>
      </div>
      {!form && <Feedback m={{ error: action.error, message: action.notice }} />}
      <div id="ad-view" role="tabpanel" aria-label={TABS.find(([key]) => key === tab)[1]}>
        {tab === "rooms" ? (
          <Suggestions
            rooms={rooms}
            date={date}
            setDate={setDate}
            picked={picked}
            setPicked={setPicked}
            drawer={drawer}
            busy={action.busy}
            onAsk={(room, rate) => {
              action.begin();
              setAsk({ room, rate });
            }}
          />
        ) : (
          <Seasons rules={rules} onEdit={edit} />
        )}
      </div>
      <div className="fd-dialogs">
        {form && <RuleForm rule={form.rule} action={action} onClose={() => setForm(null)} />}
        <ConfirmDialog
          dialog={
            ask && {
              title: `Change the price of room ${ask.room.room_number}?`,
              message: `From ${rupees(ask.room.price)} to ${rupees(ask.rate)} a night, for new bookings.`,
              confirmLabel: "Change price",
            }
          }
          busy={action.busy}
          onCancel={() => setAsk(null)}
          onConfirm={() =>
            action
              .post(
                "price-apply",
                { roomId: String(ask.room.room_id), expectedBase: String(ask.room.price), rate: ask.rate },
                `Room ${ask.room.room_number} is now ${rupees(ask.rate)} a night.`
              )
              .then(() => setAsk(null))
          }
        />
      </div>
    </div>
  );
}
