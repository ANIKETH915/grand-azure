import { useEffect, useState } from "react";
import { Plus, LayoutGrid, List, Users, Layers, BedDouble, Sparkles, Wrench } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { money, label } from "../../services/apiClient.js";
import { types, roomStates } from "../../components/staff/workspaceConstants.js";
import { Head, Field, Status, PageState, Pager, Table, Feedback, RoomMetrics, ConfirmDialog, SampleBadge } from "../../components/staff/WorkspaceUI.jsx";
import { usePage } from "../../hooks/usePage.js";
import { useMutation } from "../../hooks/useMutation.js";
import { Module } from "./advanced/AdvancedModule.jsx";
import operationsConfig from "./advanced/config/operations.json";
import "./advanced/advanced.css";

const HOUSEKEEPING_VIEW = operationsConfig.find((v) => v.label === "Housekeeping");
const FLOOR_VIEW = operationsConfig.find((v) => v.key === "floor");
const REQUESTS_VIEW = operationsConfig.find((v) => v.label === "Guest requests");
const MAINTENANCE_VIEW = operationsConfig.find((v) => v.label === "Maintenance");
const INVENTORY_VIEW = operationsConfig.find((v) => v.key === "inventory");
const MOVEMENTS_VIEW = operationsConfig.find((v) => v.key === "movements");

export function Rooms({ initialTab = "overview" }) {
  const { account, call } = useSession();
  const [query, setQuery] = useState("");
  const [serverQuery, setServerQuery] = useState("");
  useEffect(() => {
    const t = setTimeout(() => setServerQuery(query), 200);
    return () => clearTimeout(t);
  }, [query]);
  const page = usePage("/rooms", { q: serverQuery });
  const m = useMutation();
  const [section, setSection] = useState(initialTab);
  const [hkSub, setHkSub] = useState("tasks");
  const [maintSub, setMaintSub] = useState("tasks");
  const [edit, setEdit] = useState(null);
  const [status, setStatus] = useState("");
  const [category, setCategory] = useState("");
  const [viewMode, setViewMode] = useState("grid");
  const [groupBy, setGroupBy] = useState("floor");
  const [confirmState, setConfirmState] = useState(null);
  const admin = account.role === "ADMIN";

  function save(e) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    m.run(
      edit.roomId ? "/rooms/" + edit.roomId : "/rooms",
      {
        method: edit.roomId ? "PUT" : "POST",
        body: {
          roomNumber: f.get("number").trim(),
          roomType: f.get("type"),
          floor: Number(f.get("floor")),
          price: Number(f.get("price")),
          capacity: Number(f.get("capacity")),
        },
      },
      () => {
        setEdit(null);
        page.reload();
      }
    );
  }

  const filtered = (page.rows || []).filter(
    (r) =>
      (!category || r.roomType === category) &&
      (!status || r.status === status) &&
      r.roomNumber.toLowerCase().includes(query.toLowerCase())
  );

  const grouped = Object.entries(
    filtered.reduce((acc, r) => {
      const k = groupBy === "floor" ? `Floor ${r.floor}` : label(r.roomType);
      (acc[k] = acc[k] || []).push(r);
      return acc;
    }, {})
  ).sort(([a], [b]) => a.localeCompare(b, undefined, { numeric: true }));

  function renderActions(r) {
    return (
      <>
        {admin && (
          <button type="button" className="gx-link" disabled={m.busy} onClick={() => setEdit(r)}>
            Edit
          </button>
        )}
        {(admin || account.role === "STAFF") && r.status === "CLEANING" && (
          <button
            type="button"
            className="gx-link"
            disabled={m.busy}
            onClick={() =>
              m.run("/rooms/" + r.roomId + "/status", { method: "PUT", body: { status: "AVAILABLE" } }, page.reload)
            }
          >
            Mark ready
          </button>
        )}
        {admin && r.status !== "OCCUPIED" && r.status !== "MAINTENANCE" && (
          <button
            type="button"
            className="gx-link"
            disabled={m.busy}
            onClick={() =>
              setConfirmState({
                title: `Maintenance Hold · Room ${r.roomNumber}`,
                message: `Place Room ${r.roomNumber} on maintenance hold? It will be excluded from new reservations until released.`,
                confirmLabel: "Place on hold",
                run: () =>
                  m.run(
                    "/rooms/" + r.roomId + "/status",
                    { method: "PUT", body: { status: "MAINTENANCE" } },
                    () => {
                      setConfirmState(null);
                      page.reload();
                    }
                  ),
              })
            }
          >
            Maintenance
          </button>
        )}
        {admin && r.status === "MAINTENANCE" && (
          <button
            type="button"
            className="gx-link"
            disabled={m.busy}
            onClick={() =>
              m.run("/rooms/" + r.roomId + "/status", { method: "PUT", body: { status: "AVAILABLE" } }, page.reload)
            }
          >
            Mark available
          </button>
        )}
      </>
    );
  }

  return (
    <>
      <Head
        title="Rooms & Operations"
        actions={
          section === "overview" && (
            <>
              <div className="pms-tabs" role="group" aria-label="View mode">
                <button
                  type="button"
                  className={"pms-tab" + (viewMode === "grid" ? " active" : "")}
                  onClick={() => setViewMode("grid")}
                >
                  <LayoutGrid size={14} aria-hidden="true" /> Room grid
                </button>
                <button
                  type="button"
                  className={"pms-tab" + (viewMode === "table" ? " active" : "")}
                  onClick={() => setViewMode("table")}
                >
                  <List size={14} aria-hidden="true" /> Table
                </button>
              </div>
              {admin && (
                <button type="button" className="gx-btn gx-gold" onClick={() => setEdit({})}>
                  <Plus size={15} aria-hidden="true" /> Add room
                </button>
              )}
            </>
          )
        }
      >
        Room inventory, live status by floor or category, housekeeping readiness, and maintenance operations.
      </Head>

      <div className="pms-toolbar">
        <div className="pms-tabs" role="tablist" aria-label="Rooms and operations views">
          <button
            type="button"
            role="tab"
            aria-selected={section === "overview"}
            className={"pms-tab" + (section === "overview" ? " active" : "")}
            onClick={() => setSection("overview")}
          >
            <BedDouble size={14} aria-hidden="true" /> Room Overview
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={section === "housekeeping"}
            className={"pms-tab" + (section === "housekeeping" ? " active" : "")}
            onClick={() => setSection("housekeeping")}
          >
            <Sparkles size={14} aria-hidden="true" /> Housekeeping
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={section === "maintenance"}
            className={"pms-tab" + (section === "maintenance" ? " active" : "")}
            onClick={() => setSection("maintenance")}
          >
            <Wrench size={14} aria-hidden="true" /> Maintenance
          </button>
        </div>
      </div>

      {/* TAB 1: ROOM OVERVIEW */}
      {section === "overview" && (
        <>
          <RoomMetrics
            rows={page.rows ? filtered : null}
            partial={Boolean(query.trim() || category || status || page.offset > 0 || (page.rows && page.rows.length >= 50))}
          />

          <div className="pms-toolbar">
            <Field title="Search room">
              <input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Room number" />
            </Field>
            <Field title="Category">
              <select value={category} onChange={(e) => setCategory(e.target.value)}>
                <option value="">All categories</option>
                {types.map((t) => (
                  <option key={t} value={t}>
                    {label(t)}
                  </option>
                ))}
              </select>
            </Field>
            <Field title="Status">
              <select value={status} onChange={(e) => setStatus(e.target.value)}>
                <option value="">All statuses</option>
                {roomStates.map((t) => (
                  <option key={t} value={t}>
                    {label(t)}
                  </option>
                ))}
              </select>
            </Field>
            {viewMode === "grid" && (
              <Field title="Group rooms by">
                <select value={groupBy} onChange={(e) => setGroupBy(e.target.value)}>
                  <option value="floor">Floor</option>
                  <option value="category">Category</option>
                </select>
              </Field>
            )}
          </div>

          {edit && (
            <form key={edit.roomId || "new"} className="pms-form" onSubmit={save}>
              <h2>{edit.roomId ? `Edit Room ${edit.roomNumber}` : "Add New Room"}</h2>
              <Field title="Room number">
                <input name="number" defaultValue={edit.roomNumber || ""} required maxLength={20} />
              </Field>
              <Field title="Room type">
                <select name="type" defaultValue={edit.roomType || "STANDARD"}>
                  {types.map((t) => (
                    <option key={t} value={t}>
                      {label(t)}
                    </option>
                  ))}
                </select>
              </Field>
              <Field title="Floor">
                <input name="floor" type="number" min="0" max="200" defaultValue={edit.floor ?? 1} required />
              </Field>
              <Field title="Nightly rate (INR)">
                <input
                  name="price"
                  type="number"
                  min="0.01"
                  max="9999999999.99"
                  step="0.01"
                  defaultValue={edit.price || ""}
                  required
                />
              </Field>
              <Field title="Capacity">
                <input name="capacity" type="number" min="1" max="20" defaultValue={edit.capacity ?? 2} required />
              </Field>
              <div className="gx-actions">
                <button className="gx-btn gx-gold" disabled={m.busy}>
                  Save room
                </button>
                <button type="button" className="gx-btn gx-outline" onClick={() => setEdit(null)}>
                  Cancel
                </button>
              </div>
            </form>
          )}

          <Feedback m={m} />
          <PageState page={page} />

          {page.rows && viewMode === "grid" && (
            <section className="pms-panel">
              {grouped.length === 0 ? (
                <p className="pms-note">No rooms match the selected filters.</p>
              ) : (
                grouped.map(([groupTitle, list]) => (
                  <div className="pms-floor-group" key={groupTitle}>
                    <div className="pms-floor-heading">
                      <h3>{groupTitle}</h3>
                      <span>
                        {list.length} {list.length === 1 ? "room" : "rooms"}
                      </span>
                    </div>
                    <div className="pms-room-grid">
                      {list.map((r) => (
                        <article className={"pms-room-card " + r.status.toLowerCase()} key={r.roomId}>
                          <div className="pms-room-card-top">
                            <div>
                              <div className="pms-room-number">Room {r.roomNumber}</div>
                              <div style={{ fontSize: "12.5px", color: "var(--muted)" }}>
                                {label(r.roomType)}
                              </div>
                            </div>
                            <Status value={r.status} />
                          </div>
                          <div className="pms-room-meta">
                            <span>
                              <Layers size={13} aria-hidden="true" /> Floor {r.floor}
                            </span>
                            <span>
                              <Users size={13} aria-hidden="true" /> Up to {r.capacity}
                            </span>
                          </div>
                          <div className="pms-room-price">
                            {money(r.price)} <small style={{ fontWeight: 500, color: "var(--muted)" }}>/ night</small>
                          </div>
                          <SampleBadge kind="rooms" id={r.roomId} />
                          <div className="pms-room-card-actions">{renderActions(r)}</div>
                        </article>
                      ))}
                    </div>
                  </div>
                ))
              )}
              <Pager page={page} />
            </section>
          )}

          {page.rows && viewMode === "table" && (
            <section className="pms-panel">
              <Table
                headers={["Room", "Category", "Floor", "Capacity", "Nightly Rate", "Status", "Actions"]}
                rows={filtered}
                emptyText="No rooms match the selected filters."
                render={(r) => (
                  <tr key={r.roomId}>
                    <td>
                      <strong>{r.roomNumber}</strong>
                      <div><SampleBadge kind="rooms" id={r.roomId} /></div>
                    </td>
                    <td>{label(r.roomType)}</td>
                    <td>{r.floor}</td>
                    <td>{r.capacity}</td>
                    <td>{money(r.price)}</td>
                    <td>
                      <Status value={r.status} />
                    </td>
                    <td>
                      <div className="pms-row-actions">{renderActions(r)}</div>
                    </td>
                  </tr>
                )}
              />
              <Pager page={page} />
            </section>
          )}
        </>
      )}

      {/* TAB 2: HOUSEKEEPING */}
      {section === "housekeeping" && (
        <div className="ga-advanced">
          <div className="ga-module-tabs" role="tablist" aria-label="Housekeeping tools">
            {[
              ["tasks", "Housekeeping Tasks"],
              ["floor", "Floor Readiness Map"],
              ["requests", "Guest Requests"],
            ].map(([k, title]) => (
              <button
                key={k}
                type="button"
                role="tab"
                aria-selected={hkSub === k}
                className={"ga-module-tab" + (hkSub === k ? " active" : "")}
                onClick={() => setHkSub(k)}
              >
                {title}
              </button>
            ))}
          </div>
          <Module
            key={"hk-" + hkSub}
            view={hkSub === "floor" ? FLOOR_VIEW : hkSub === "requests" ? REQUESTS_VIEW : HOUSEKEEPING_VIEW}
            booking=""
            setBooking={() => {}}
            openTab={() => {}}
            admin={admin}
            call={call}
          />
        </div>
      )}

      {/* TAB 3: MAINTENANCE */}
      {section === "maintenance" && (
        <div className="ga-advanced">
          <div className="ga-module-tabs" role="tablist" aria-label="Maintenance tools">
            {[
              ["tasks", "Maintenance Tasks"],
              ["inventory", "Supplies & Inventory"],
              ...(MOVEMENTS_VIEW ? [["movements", "Stock History"]] : []),
            ].map(([k, title]) => (
              <button
                key={k}
                type="button"
                role="tab"
                aria-selected={maintSub === k}
                className={"ga-module-tab" + (maintSub === k ? " active" : "")}
                onClick={() => setMaintSub(k)}
              >
                {title}
              </button>
            ))}
          </div>
          <Module
            key={"maint-" + maintSub}
            view={
              maintSub === "movements" && MOVEMENTS_VIEW
                ? MOVEMENTS_VIEW
                : maintSub === "inventory"
                  ? INVENTORY_VIEW
                  : MAINTENANCE_VIEW
            }
            booking=""
            setBooking={() => {}}
            openTab={() => {}}
            admin={admin}
            call={call}
          />
        </div>
      )}

      <ConfirmDialog
        dialog={confirmState}
        busy={m.busy}
        onCancel={() => setConfirmState(null)}
        onConfirm={() => confirmState?.run?.()}
      />
    </>
  );
}
