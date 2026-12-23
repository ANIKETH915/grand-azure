import { useState, useRef } from "react";
import { useNavigate } from "react-router-dom";
import { AlertCircle } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { Field } from "../../components/staff/WorkspaceUI.jsx";

export function ChangePassword({ required = false }) {
  const { call, logout, account } = useSession();
  const nav = useNavigate();
  const lock = useRef(false);
  const door = account.role === "ADMIN" ? "/admin/login" : "/staff/login";
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function submit(e) {
    e.preventDefault();
    if (lock.current) return;
    const f = new FormData(e.currentTarget);
    const next = f.get("newPassword");
    if (next !== f.get("confirmation") || new TextEncoder().encode(next).length > 72) {
      setError("The two new passwords must match and be no longer than 72 characters.");
      return;
    }
    lock.current = true;
    setBusy(true);
    setError("");
    try {
      await call("/auth/password", {
        method: "POST",
        body: {
          currentPassword: f.get("currentPassword"),
          newPassword: next,
        },
      });
      logout();
      nav(door, { replace: true });
    } catch (err) {
      setError(err.message);
    } finally {
      lock.current = false;
      setBusy(false);
    }
  }

  return (
    <div className={"pms-password-wrap" + (required ? " is-alone" : "")}>
      <section className="pms-panel">
        <h1>{required ? "Choose your own password" : "Change password"}</h1>
        <p className="pms-note">
          {required
            ? "Replace the temporary password you were given."
            : "You will be signed out everywhere and asked to sign in again."}{" "}
          Use at least 12 characters.
        </p>

        <form onSubmit={submit}>
          <Field title="Current password">
            <input
              name="currentPassword"
              type="password"
              required
              maxLength={72}
              autoComplete="current-password"
            />
          </Field>
          <Field title="New password">
            <input
              name="newPassword"
              type="password"
              required
              minLength={12}
              maxLength={72}
              autoComplete="new-password"
            />
          </Field>
          <Field title="New password again">
            <input
              name="confirmation"
              type="password"
              required
              minLength={12}
              maxLength={72}
              autoComplete="new-password"
            />
          </Field>
          {error && (
            <div className="pms-banner error" role="alert">
              <AlertCircle size={16} aria-hidden="true" />
              <span>{error}</span>
            </div>
          )}
          <div className="ga-actions">
            <button className="gx-btn gx-gold" disabled={busy}>
              {busy ? "Saving…" : "Change password"}
            </button>
            <button
              type="button"
              className="gx-btn gx-outline"
              disabled={busy}
              onClick={() => {
                logout();
                nav(door, { replace: true });
              }}
            >
              Sign out
            </button>
          </div>
        </form>
      </section>
    </div>
  );
}
