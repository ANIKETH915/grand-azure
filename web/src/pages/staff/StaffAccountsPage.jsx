import { useState } from "react";
import { Link } from "react-router-dom";
import { UserPlus, History, ShieldCheck } from "lucide-react";
import { field, Pager, Result, Feedback } from "../../components/staff/AccountUI.jsx";
import { Head, Metric, Status, ConfirmDialog } from "../../components/staff/WorkspaceUI.jsx";
import { useRecords } from "../../hooks/useStaffRecords.js";
import { useSave } from "../../hooks/useStaffSave.js";

export function StaffAccounts() {
  const data = useRecords("/staff");
  const save = useSave();
  const [form, setForm] = useState(null);
  const [query, setQuery] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [confirmState, setConfirmState] = useState(null);

  const all = data.rows || [];
  const rows = all.filter((s) => {
    if (statusFilter === "active" && !s.active) return false;
    if (statusFilter === "inactive" && s.active) return false;
    return [s.username, s.fullName, s.email, s.phone].some((v) =>
      String(v || "")
        .toLowerCase()
        .includes(query.toLowerCase())
    );
  });

  function submit(e) {
    e.preventDefault();
    const f = new FormData(e.currentTarget);
    const body =
      form.mode === "reset"
        ? { temporaryPassword: f.get("temporaryPassword") }
        : {
            fullName: String(f.get("fullName") || "").trim(),
            email: String(f.get("email") || "").trim() || null,
            phone: String(f.get("phone") || "").trim() || null,
            ...(form.mode === "create"
              ? {
                  username: String(f.get("username") || "").trim(),
                  temporaryPassword: f.get("temporaryPassword"),
                }
              : {}),
          };
    if (
      form.mode !== "edit" &&
      (body.temporaryPassword !== f.get("confirmPassword") ||
        new TextEncoder().encode(body.temporaryPassword).length > 72)
    ) {
      e.currentTarget.elements.confirmPassword.setCustomValidity(
        "Passwords must match and use at most 72 UTF-8 bytes."
      );
      e.currentTarget.elements.confirmPassword.reportValidity();
      return;
    }
    save.run(
      form.mode === "create"
        ? "/staff"
        : "/staff/" + form.staffId + (form.mode === "reset" ? "/reset-password" : ""),
      form.mode === "edit" ? "PUT" : "POST",
      body,
      () => {
        setForm(null);
        data.reload();
      }
    );
  }

  return (
    <>
      <Head
        title="Staff Management"
        actions={
          <>
            <Link className="gx-btn gx-outline" to="/staff/audit">
              <History size={15} aria-hidden="true" /> Audit history
            </Link>
            <button
              type="button"
              className="gx-btn gx-gold"
              disabled={save.busy}
              onClick={() => setForm({ mode: "create" })}
            >
              <UserPlus size={15} aria-hidden="true" /> Create staff account
            </button>
          </>
        }
      >
        Provision employee accounts, update contact details, reset temporary passwords, and control account status.
      </Head>

      {data.rows && (
        <div className="pms-metrics">
          <Metric name="Accounts on page" value={all.length} />
          <Metric name="Active" value={all.filter((s) => s.active).length} tone="available" />
          <Metric name="Inactive" value={all.filter((s) => !s.active).length} tone="maintenance" />
          <Metric
            name="Password reset pending"
            value={all.filter((s) => s.mustChangePassword).length}
            tone="cleaning"
          />
        </div>
      )}

      <div className="pms-toolbar">
        <label className="gx-field">
          <span>Search directory</span>
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Name, username, email or phone"
          />
        </label>
        <label className="gx-field">
          <span>Account status</span>
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
            <option value="">All accounts</option>
            <option value="active">Active only</option>
            <option value="inactive">Inactive only</option>
          </select>
        </label>
      </div>

      {form && (
        <form
          className="pms-form pms-staff-form"
          key={form.mode + ":" + (form.staffId || 0)}
          onSubmit={submit}
        >
          <h2>
            {form.mode === "create"
              ? "New Staff Account"
              : form.mode === "edit"
                ? `Edit Staff · ${form.username}`
                : `Reset Temporary Password · ${form.username}`}
          </h2>
          {form.mode === "create" &&
            field("Username", "username", {
              required: true,
              minLength: 3,
              maxLength: 80,
              pattern: "[A-Za-z0-9_.\\-]{3,80}",
              autoComplete: "off",
            })}
          {form.mode !== "reset" && (
            <>
              {field("Full name", "fullName", {
                required: true,
                maxLength: 120,
                defaultValue: form.fullName || "",
              })}
              {field("Email (optional)", "email", {
                type: "email",
                maxLength: 254,
                defaultValue: form.email || "",
              })}
              {field("Phone (optional)", "phone", {
                type: "tel",
                maxLength: 32,
                defaultValue: form.phone || "",
                placeholder: "+91",
              })}
            </>
          )}
          {form.mode !== "edit" && (
            <>
              {field("Temporary password", "temporaryPassword", {
                type: "password",
                required: true,
                minLength: 12,
                maxLength: 72,
                autoComplete: "new-password",
                onChange: (e) => e.currentTarget.form.elements.confirmPassword.setCustomValidity(""),
              })}
              {field("Confirm temporary password", "confirmPassword", {
                type: "password",
                required: true,
                minLength: 12,
                maxLength: 72,
                autoComplete: "new-password",
                onChange: (e) => e.currentTarget.setCustomValidity(""),
              })}
              <p>
                Share the temporary password privately. The employee must replace it before accessing hotel records.
              </p>
            </>
          )}
          <div className="gx-actions">
            <button className="gx-btn gx-gold" disabled={save.busy}>
              {save.busy ? "Saving…" : "Save"}
            </button>
            <button
              type="button"
              className="gx-btn gx-outline"
              disabled={save.busy}
              onClick={() => setForm(null)}
            >
              Cancel
            </button>
          </div>
        </form>
      )}

      <Feedback state={save} />
      <Result data={data} />

      {data.rows && (
        <section className="pms-panel">
          <div className="gx-table-scroll" tabIndex={0} aria-label="Staff directory">
            <table className="gx-table">
              <thead>
                <tr>
                  {["Employee", "Contact", "Role", "Status", "Actions"].map((h) => (
                    <th key={h} scope="col">
                      {h}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {rows.length === 0 ? (
                  <tr>
                    <td colSpan={5} style={{ textAlign: "center", padding: "24px", color: "var(--muted)" }}>
                      No staff accounts match your search or status filter on this page.
                    </td>
                  </tr>
                ) : rows.map((s) => (
                  <tr key={s.staffId}>
                    <td>
                      <strong>{s.fullName}</strong>
                      <div style={{ fontSize: "12px", color: "var(--muted)" }}>@{s.username}</div>
                    </td>
                    <td>
                      <div>{s.email || "—"}</div>
                      <div style={{ fontSize: "12px", color: "var(--muted)" }}>{s.phone || "—"}</div>
                    </td>
                    <td>
                      <span className={"pms-pill " + (s.role === "ADMIN" ? "pending" : "good")}>
                        {s.role === "ADMIN" ? "Admin" : "Staff"}
                      </span>
                    </td>
                    <td>
                      <Status value={s.active ? "ACTIVE" : "INACTIVE"} />
                      {s.mustChangePassword && (
                        <div style={{ fontSize: "11.5px", color: "var(--warning-text)", marginTop: "3px" }}>
                          Password change required
                        </div>
                      )}
                    </td>
                    <td>
                      <div className="pms-row-actions">
                        {s.role === "STAFF" ? (
                          <>
                            <button
                              type="button"
                              className="gx-link"
                              disabled={save.busy}
                              onClick={() => setForm({ ...s, mode: "edit" })}
                            >
                              Edit
                            </button>
                            <button
                              type="button"
                              className="gx-link"
                              disabled={save.busy}
                              onClick={() => setForm({ ...s, mode: "reset" })}
                            >
                              Reset password
                            </button>
                            <button
                              type="button"
                              className="gx-btn gx-outline"
                              disabled={save.busy}
                              onClick={() =>
                                setConfirmState({
                                  title: (s.active ? "Deactivate " : "Activate ") + s.fullName,
                                  message: s.active
                                    ? `Deactivate ${s.fullName} (@${s.username})? Their active workspace sessions will stop immediately.`
                                    : `Re-activate ${s.fullName} (@${s.username}) so they can sign in again?`,
                                  confirmLabel: s.active ? "Deactivate" : "Activate",
                                  run: () =>
                                    save.run(
                                      "/staff/" + s.staffId + "/active",
                                      "PUT",
                                      { active: !s.active },
                                      () => {
                                        setConfirmState(null);
                                        data.reload();
                                      }
                                    ),
                                })
                              }
                            >
                              {s.active ? "Deactivate" : "Activate"}
                            </button>
                          </>
                        ) : (
                          <span
                            style={{
                              display: "inline-flex",
                              alignItems: "center",
                              gap: "5px",
                              fontSize: "12px",
                              color: "var(--muted)",
                            }}
                          >
                            <ShieldCheck size={14} aria-hidden="true" /> Protected administrator
                          </span>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pager data={data} />
        </section>
      )}

      <ConfirmDialog
        dialog={confirmState}
        busy={save.busy}
        onCancel={() => setConfirmState(null)}
        onConfirm={() => confirmState?.run?.()}
      />
    </>
  );
}
