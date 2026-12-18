import { useState, useRef } from "react";
import { useNavigate } from "react-router-dom";
import { KeyRound, AlertCircle } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { field } from "../../components/staff/AccountUI.jsx";

export function ChangePassword({ required = false }) {
  const { call, logout } = useSession();
  const nav = useNavigate();
  const lock = useRef(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function submit(e) {
    e.preventDefault();
    if (lock.current) return;
    const f = new FormData(e.currentTarget);
    const next = f.get("newPassword");
    if (next !== f.get("confirmation") || new TextEncoder().encode(next).length > 72) {
      setError("Passwords must match and use at most 72 UTF-8 bytes.");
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
      nav("/login", { replace: true });
    } catch (err) {
      setError(err.message);
    } finally {
      lock.current = false;
      setBusy(false);
    }
  }

  return (
    <div className="pms-password-wrap">
      <section className="pms-panel pms-password-page">
        <div className="pms-password-head">
          <div className="pms-password-icon" aria-hidden="true">
            <KeyRound size={20} />
          </div>
          <div>
            <h1>{required ? "Replace Temporary Password" : "Change Password"}</h1>
            <p className="pms-note" style={{ margin: "4px 0 0" }}>
              {required
                ? "Set a private password before accessing hotel operations."
                : "Updating your password signs you out of all active sessions."}{" "}
              Use 12 to 72 characters.
            </p>
          </div>
        </div>

        <form onSubmit={submit}>
          {field("Current password", "currentPassword", {
            type: "password",
            required: true,
            maxLength: 72,
            autoComplete: "current-password",
          })}
          {field("New password", "newPassword", {
            type: "password",
            required: true,
            minLength: 12,
            maxLength: 72,
            autoComplete: "new-password",
          })}
          {field("Confirm new password", "confirmation", {
            type: "password",
            required: true,
            minLength: 12,
            maxLength: 72,
            autoComplete: "new-password",
          })}
          {error && (
            <div className="pms-banner error" role="alert" style={{ margin: 0 }}>
              <AlertCircle size={16} aria-hidden="true" />
              <span>{error}</span>
            </div>
          )}
          <div className="gx-actions">
            <button className="gx-btn gx-gold" disabled={busy}>
              {busy ? "Saving…" : "Update password"}
            </button>
            <button
              type="button"
              className="gx-btn gx-outline"
              disabled={busy}
              onClick={() => {
                logout();
                nav("/login", { replace: true });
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
