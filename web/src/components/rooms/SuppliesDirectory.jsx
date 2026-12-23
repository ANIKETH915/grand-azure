import { useState } from "react";
import { BedDouble, Bath, CreditCard, Package, PackageOpen, PlusCircle, Search, SprayCan, Utensils, Wine, Wrench } from "lucide-react";
import { formatTime } from "../../utils/auditTime.js";
import { DataState } from "../workspace/Panel.jsx";
import { Facts } from "../frontdesk/parts.jsx";
import { LedgerEntry, moveWithArrows } from "./RepairsLedger.jsx";
import { StateChip, StatusSummary } from "./parts.jsx";
import { PAGE } from "./TaskBoard.jsx";

const STOCK = {
  IN_STOCK: { name: "In stock", tone: "good" },
  LOW_STOCK: { name: "Low stock", tone: "warn" },
  OUT_OF_STOCK: { name: "Out of stock", tone: "bad" },
};

/** A picture for the hotel's own category words; anything else is a box. */
const ICONS = [
  [/linen|bed|sheet|pillow|blanket/i, BedDouble],
  [/clean|detergent|housekeep|laundry/i, SprayCan],
  [/toilet|bath|soap|shampoo|towel|amenit/i, Bath],
  [/mini.?bar|drink|beverage|water|wine/i, Wine],
  [/key|card|station|paper/i, CreditCard],
  [/food|kitchen|snack|cutlery/i, Utensils],
  [/repair|maint|electric|tool|bulb/i, Wrench],
];
const iconFor = (item) => (ICONS.find(([re]) => re.test(item.category)) || ICONS.find(([re]) => re.test(item.name)) || [null, Package])[1];

export const signed = (n) => (Number(n) > 0 ? "+" : "−") + Math.abs(Number(n)).toLocaleString("en-IN");
const amount = (item) => `${Number(item.stock).toLocaleString("en-IN")} ${item.unit}`;

export function SuppliesDirectory({ stock, history, tab, setTab, desk }) {
  const [state, setState] = useState("");
  const [query, setQuery] = useState("");
  const [picked, setPicked] = useState(null);
  const [limit, setLimit] = useState(PAGE);
  const all = stock.rows || [];
  const count = (s) => (stock.rows ? all.filter((i) => i.status === s).length : undefined);
  const q = query.trim().toLowerCase();
  const items = all.filter((i) => (!state || i.status === state) && [i.name, i.category, i.sku].some((v) => String(v).toLowerCase().includes(q)));
  const moves = history.rows || [];
  const list = tab === "history" ? moves : items;

  return (
    <section className="rm-panel" aria-labelledby="rm-supplies">
      <header>
        <h2 id="rm-supplies">Operational supplies</h2>
        <div className="fd-toggle" role="group" aria-label="Supplies view">
          {[["items", "Items"], ["history", "Stock history"]].map(([key, name]) => (
            <button key={key} type="button" aria-pressed={tab === key} onClick={() => { setTab(key); setLimit(PAGE); }}>
              {name}
            </button>
          ))}
        </div>
        {desk.admin && (
          <button type="button" className="gx-btn gx-outline is-small" onClick={() => desk.ask({ type: "item" })}>
            <PlusCircle size={16} aria-hidden="true" /> Add item
          </button>
        )}
      </header>
      {tab === "items" ? (
        <>
          <StatusSummary
            name="Filter supplies"
            value={state}
            onChange={setState}
            partial={stock.partial}
            items={[
              { key: "", title: "All", count: stock.rows?.length },
              { key: "IN_STOCK", title: "In stock", count: count("IN_STOCK"), tone: "good" },
              { key: "LOW_STOCK", title: "Low", count: count("LOW_STOCK"), tone: "warn" },
              { key: "OUT_OF_STOCK", title: "Out", count: count("OUT_OF_STOCK"), tone: "bad" },
            ]}
          />
          {all.length > 6 && (
            <label className="fd-filter is-wide rm-find">
              <Search size={17} aria-hidden="true" />
              <input type="search" value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Item, category or code" aria-label="Find an item" />
            </label>
          )}
          <DataState data={stock} what="supplies" lines={4} />
          <ul className="rm-ledger" onKeyDown={moveWithArrows}>
            {items.slice(0, limit).map((item) => {
              const Icon = iconFor(item);
              return (
                <LedgerEntry
                  key={item.id}
                  id={"i" + item.id}
                  open={picked === item.id}
                  onToggle={() => setPicked((v) => (v === item.id ? null : item.id))}
                  lead={<span className="rm-supply-icon"><Icon size={26} strokeWidth={1.4} aria-hidden="true" /></span>}
                  title={item.name}
                  note={`${item.category}, ${amount(item)}`}
                  end={<StateChip state={STOCK[item.status] || { name: item.status, tone: "plain" }} />}
                >
                  <Facts
                    className="rm-facts"
                    rows={[
                      ["In store now", amount(item)],
                      ["Reorder at", `${Number(item.reorder_level).toLocaleString("en-IN")} ${item.unit}`],
                      ["Item code", item.sku],
                    ]}
                  />
                  <div className="rm-actions">
                    <button type="button" className="gx-btn gx-gold is-small" disabled={desk.busy} onClick={() => desk.ask({ type: "stock", item })}>
                      <PlusCircle size={16} aria-hidden="true" /> Add or remove stock
                    </button>
                    {desk.admin && (
                      <button type="button" className="gx-btn gx-outline is-small" disabled={desk.busy} onClick={() => desk.ask({ type: "item", item })}>
                        Edit item
                      </button>
                    )}
                  </div>
                </LedgerEntry>
              );
            })}
          </ul>
        </>
      ) : (
        <>
          <DataState data={history} what="stock changes" lines={4} />
          <ul className="rm-ledger">
            {moves.slice(0, limit).map((move) => (
              <li key={move.id} className="rm-record is-plain">
                <div>
                  <b className={"rm-delta" + (move.delta > 0 ? " is-plus" : "")}>{signed(move.delta)}</b>
                  <span className="rm-entry-text">
                    <strong>{move.name}</strong>
                    <span>{move.reason}</span>
                  </span>
                  <span className="rm-record-end">
                    <small>{formatTime(move.created_at)}</small>
                    <small>Staff no. {move.actor_id}</small>
                  </span>
                </div>
              </li>
            ))}
          </ul>
        </>
      )}
      {list.length > limit && (
        <button type="button" className="gx-btn gx-outline rm-more" onClick={() => setLimit((n) => n + PAGE)}>
          Show more ({list.length - limit} left)
        </button>
      )}
      {(tab === "history" ? history.rows : stock.rows) && !list.length && (
        <div className="rm-calm">
          <PackageOpen size={22} strokeWidth={1.5} aria-hidden="true" />
          <strong>{tab === "history" ? "No stock changes yet" : all.length ? "No items match" : "No supplies added yet"}</strong>
          {tab === "items" && !all.length && <span>{desk.admin ? "Add the items the hotel keeps." : "An administrator adds the items the hotel keeps."}</span>}
        </div>
      )}
    </section>
  );
}
