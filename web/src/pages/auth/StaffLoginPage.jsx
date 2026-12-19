import { useState, useRef } from "react";
import { Link, useNavigate } from "react-router-dom";
import { ArrowLeft, ArrowRight, ShieldCheck, UserCheck, Sparkles } from "lucide-react";
import { motion, useReducedMotion } from "motion/react";
import { useSession } from "../../context/SessionContext.jsx";
import { useBackendReadiness } from "../../context/BackendReadinessContext.jsx";
import { BackendStatusIndicator } from "../../components/ui/BackendStatusIndicator.jsx";
import { ThemeButton } from "../../components/ui/ThemeToggle.jsx";
import { Password } from "../../components/ui/PasswordField.jsx";
import { safeErrorMessage } from "../../services/apiClient.js";

const PORTAL_CONFIG = {
  admin: {
    expectedRole: "ADMIN",
    portalTag: "Administration Portal",
    visualKicker: "ADMINISTRATION",
    visualTitle: "Welcome to Grand Azure",
    visualCopy: "Manage hotel operations from one secure workspace.",
    visualCaption: "Internal administration workspace",
    visualImage: "/landing/admin-login-3d.webp",
    heading: "Admin Sign In",
    description: "Manage hotel operations, employee accounts, reports and system settings.",
    usernameLabel: "Admin username",
    submitLabel: "Admin Sign In",
    buttonClass: "gx-btn gx-navy gx-wide",
    helperText: "Access is restricted to authorized administrators. Contact your system administrator for access assistance.",
    switchLabel: "Staff Sign In",
    switchPrompt: "Looking for hotel staff access?",
    switchTo: "/staff/login",
    Icon: ShieldCheck,
  },
  staff: {
    expectedRole: "STAFF",
    portalTag: "Staff Operations Portal",
    visualKicker: "HOTEL OPERATIONS",
    visualTitle: "Welcome to Grand Azure",
    visualCopy: "Manage hotel operations from one secure workspace.",
    visualCaption: "Internal hotel management workspace",
    visualImage: "/landing/staff-login-3d.webp",
    heading: "Staff Sign In",
    description: "Manage guest records, reservations, rooms and daily hotel operations.",
    usernameLabel: "Staff username",
    submitLabel: "Staff Sign In",
    buttonClass: "gx-btn gx-gold gx-wide",
    helperText: "Staff accounts are created by the hotel administrator. Contact your administrator if you need access or a password reset.",
    switchLabel: "Admin Sign In",
    switchPrompt: "Signing in as a hotel administrator?",
    switchTo: "/admin/login",
    Icon: UserCheck,
  },
  general: {
    expectedRole: null,
    portalTag: "Authorized Workspace",
    visualKicker: "HOTEL OPERATIONS",
    visualTitle: "Welcome to Grand Azure",
    visualCopy: "Manage hotel operations from one secure workspace.",
    visualCaption: "Internal hotel management workspace",
    visualImage: "/landing/staff-login-3d.webp",
    heading: "Staff Sign In",
    description: "Access is restricted to authorized administrators and hotel staff.",
    usernameLabel: "Staff username",
    submitLabel: "Sign In",
    buttonClass: "gx-btn gx-gold gx-wide",
    helperText: "Staff accounts are created by the hotel administrator. Contact your administrator if you need access or a password reset.",
    switchLabel: null,
    switchPrompt: null,
    switchTo: null,
    Icon: UserCheck,
  },
};

export function PortalLogin({ mode = "general" }) {
  const config = PORTAL_CONFIG[mode] || PORTAL_CONFIG.general;
  const { isReady: backendReady } = useBackendReadiness();
  const {
    login,
    startDemo,
    endDemo,
    logout,
    account,
    isDemo,
    restoring,
    demoNotice,
    clearDemoNotice,
  } = useSession();
  const nav = useNavigate();
  const reduce = useReducedMotion();
  const [identifier, setIdentifier] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [demoBusyRole, setDemoBusyRole] = useState("");
  const lock = useRef(false);
  const PortalIcon = config.Icon;

  const roleMismatchWhenSignedIn =
    Boolean(account && config.expectedRole && account.role !== config.expectedRole);

  async function submit(e) {
    e.preventDefault();
    if (lock.current || !backendReady) return;
    lock.current = true;
    setBusy(true);
    setError("");
    clearDemoNotice?.();
    try {
      await login({
        accountType: "STAFF",
        identifier: identifier.trim(),
        password,
        expectedRole: config.expectedRole,
      });
      setPassword("");
      nav("/staff", { replace: true });
    } catch (err) {
      setError(safeErrorMessage(err, "Unable to sign in. Please check your credentials and try again."));
    } finally {
      lock.current = false;
      setBusy(false);
    }
  }

  async function launchDemo(role) {
    if (lock.current || !backendReady) return;
    lock.current = true;
    setDemoBusyRole(role);
    setBusy(true);
    setError("");
    clearDemoNotice?.();
    try {
      const identity = await startDemo(role);
      if (identity) {
        setPassword("");
        nav("/staff", { replace: true });
      }
    } catch (err) {
      setError(safeErrorMessage(err, "Could not start a demo session right now. Please try again."));
    } finally {
      lock.current = false;
      setDemoBusyRole("");
      setBusy(false);
    }
  }

  return (
    <div className={`gx-auth gx-auth-${mode}`}>
      <aside
        className="gx-auth-visual"
        style={{
          backgroundImage: `linear-gradient(180deg,rgba(11,27,45,.86) 0%,rgba(11,27,45,.36) 44%,rgba(11,27,45,.88) 100%),url('${config.visualImage}')`,
        }}
      >
        <Link className="brand gx-auth-brand" to="/">
          <img src="/brand.svg" width="40" height="40" alt="" />
          <span>
            GRAND AZURE
            <small>HOTEL MANAGEMENT SYSTEM</small>
          </span>
        </Link>

        <div className="gx-auth-visual-copy">
          <p className="gx-kicker">{config.visualKicker}</p>
          <h1>{config.visualTitle}</h1>
          <p>{config.visualCopy}</p>
        </div>

        <small>{config.visualCaption}</small>
      </aside>

      <main className="gx-auth-main">
        <div className="gx-auth-top">
          <Link to="/">
            <ArrowLeft size={17} aria-hidden="true" /> Back to home
          </Link>
          <ThemeButton />
        </div>

        <motion.div
          className="gx-auth-form"
          initial={reduce ? false : { opacity: 0, y: 8 }}
          animate={{ opacity: 1, y: 0 }}
        >
          <img src="/brand.svg" width="44" height="44" alt="" />
          <p className="gx-auth-portal-tag">
            <PortalIcon size={14} aria-hidden="true" />
            <span>{config.portalTag}</span>
          </p>
          <h1>{config.heading}</h1>
          <p>{config.description}</p>

          <div style={{ marginTop: "14px", display: "flex", justifyContent: "center" }}>
            <BackendStatusIndicator />
          </div>

          {demoNotice?.text && (
            <div className={`gx-demo-status gx-demo-status-${demoNotice.tone || "info"}`} role="status">
              <span>{demoNotice.text}</span>
            </div>
          )}

          {restoring ? (
            <div className="gx-message" role="status">
              Checking active demo workspace…
            </div>
          ) : account ? (
            <div className="gx-message">
              {roleMismatchWhenSignedIn ? (
                <>
                  <p>
                    You are currently signed in with a{isDemo ? " Demo " : " "}
                    <strong>{account.role === "ADMIN" ? "Administrator" : "Staff"}</strong>{" "}
                    account. {isDemo ? "End the demo" : "Sign out"} to use {config.heading}, or continue to your active workspace.
                  </p>
                  <div className="gx-actions">
                    <Link className="gx-btn gx-gold" to="/staff">
                      Open workspace
                    </Link>
                    <button
                      type="button"
                      className="gx-btn gx-outline"
                      disabled={busy}
                      onClick={() => (isDemo ? endDemo() : logout())}
                    >
                      {isDemo ? "End Demo" : "Sign out"}
                    </button>
                  </div>
                </>
              ) : (
                <div className="gx-actions" style={{ justifyContent: "space-between", alignItems: "center" }}>
                  <Link to="/staff">Open workspace →</Link>
                  {isDemo && (
                    <button
                      type="button"
                      className="gx-btn gx-outline"
                      disabled={busy}
                      onClick={() => endDemo()}
                    >
                      End Demo
                    </button>
                  )}
                </div>
              )}
            </div>
          ) : (
            <>
              <form onSubmit={submit}>
                <div className="gx-field">
                  <label htmlFor={`identifier-${mode}`}>{config.usernameLabel}</label>
                  <input
                    id={`identifier-${mode}`}
                    autoComplete="username"
                    required
                    maxLength={80}
                    disabled={busy}
                    value={identifier}
                    onChange={(e) => setIdentifier(e.target.value)}
                  />
                </div>

                <Password
                  id={`password-${mode}`}
                  label="Password"
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                />

                {error && (
                  <p className="gx-error" role="alert">
                    {error}
                  </p>
                )}

                <button className={config.buttonClass} disabled={busy || !backendReady}>
                  {busy && !demoBusyRole ? "Signing in…" : config.submitLabel}
                  <ArrowRight size={17} aria-hidden="true" />
                </button>

                <p className="gx-small">{config.helperText}</p>
              </form>

              <div className="gx-demo-panel" aria-label="Interactive live demo">
                <div className="gx-demo-panel-head">
                  <Sparkles size={14} aria-hidden="true" />
                  <span>Interactive Demo · No credentials required</span>
                </div>
                <p className="gx-demo-panel-copy">
                  Launch a private 2-hour temporary workspace with minimal sample records. Data resets when your session ends.
                </p>
                <div className="gx-demo-actions">
                  <button
                    type="button"
                    className="gx-btn gx-navy"
                    disabled={busy || !backendReady}
                    onClick={() => launchDemo("ADMIN")}
                  >
                    {demoBusyRole === "ADMIN" ? "Starting Admin Demo…" : "Try Admin Demo"}
                  </button>
                  <button
                    type="button"
                    className="gx-btn gx-gold"
                    disabled={busy || !backendReady}
                    onClick={() => launchDemo("STAFF")}
                  >
                    {demoBusyRole === "STAFF" ? "Starting Staff Demo…" : "Try Staff Demo"}
                  </button>
                </div>
              </div>
            </>
          )}

          <div className="gx-auth-switch">
            {config.switchTo ? (
              <p>
                {config.switchPrompt}{" "}
                <Link to={config.switchTo}>{config.switchLabel}</Link>
              </p>
            ) : (
              <p className="gx-auth-portal-links">
                <Link to="/admin/login">Admin Sign In</Link>
                <span aria-hidden="true">·</span>
                <Link to="/staff/login">Staff Sign In</Link>
              </p>
            )}
          </div>
        </motion.div>

        <p className="gx-auth-note">
          Grand Azure · Hotel Management System · Authorized staff only
        </p>
      </main>
    </div>
  );
}

export function AdminLoginPage() {
  return <PortalLogin mode="admin" />;
}

export function StaffLoginPage() {
  return <PortalLogin mode="staff" />;
}

export default function LegacyLoginPage() {
  return <PortalLogin mode="general" />;
}
