import { useEffect, useState, useRef } from "react";
import { Link, useNavigate } from "react-router-dom";
import { Building2, LockKeyhole, UserRound } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { useBackendReadiness } from "../../context/BackendReadinessContext.jsx";
import { AuthFrame } from "./AuthFrame.jsx";
import { AuthField, focusFirstError } from "./AuthField.jsx";
import { DemoInvitation } from "./DemoInvitation.jsx";
import { useDemoLaunch } from "../../hooks/useDemoLaunch.js";
import { ConnectionStatus } from "./ConnectionStatus.jsx";
import { safeErrorMessage } from "../../services/apiClient.js";

const PORTAL_CONFIG = {
  admin: {
    expectedRole: "ADMIN",
    heading: "Administrator sign in",
    lead: "Prices, reports, refunds and staff accounts.",
    idLabel: "Email or username",
    idMissing: "Enter your email or username",
    refused: "That name and password don't match. Check them and try again.",
  },
  staff: {
    expectedRole: "STAFF",
    heading: "Staff sign in",
    lead: "Front desk, rooms and guest bills.",
    idLabel: "Staff ID",
    idMissing: "Enter your staff ID",
    refused: "Those details don't match. Check the hotel ID, staff ID and password.",
  },
};

export function PortalLogin({ mode }) {
  const config = PORTAL_CONFIG[mode];
  const { isReady: backendReady, isUnavailable } = useBackendReadiness();
  const {
    login,
    endDemo,
    logout,
    account,
    isDemo,
    restoring,
    demoNotice,
    clearDemoNotice,
  } = useSession();
  const nav = useNavigate();
  const [hotelId, setHotelId] = useState("");
  const [identifier, setIdentifier] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [missing, setMissing] = useState({});
  const [signingIn, setSigningIn] = useState(false);
  const lock = useRef(false);
  const demo = useDemoLaunch(lock);
  const busy = signingIn || Boolean(demo.opening);

  // The page stays mounted when the visitor changes doors, so an old message must not follow them.
  useEffect(() => {
    setError("");
    setMissing({});
    setIdentifier("");
    setPassword("");
    demo.clearError();
  }, [mode]);

  const roleMismatchWhenSignedIn =
    Boolean(account && config.expectedRole && account.role !== config.expectedRole);

  async function submit(e) {
    e.preventDefault();
    if (lock.current || !backendReady) return;
    const empty = {
      username: identifier.trim() ? "" : config.idMissing,
      password: password ? "" : "Enter your password",
    };
    setMissing(empty);
    if (empty.username || empty.password) {
      setError("");
      focusFirstError(e.currentTarget, empty);
      return;
    }
    lock.current = true;
    setSigningIn(true);
    setError("");
    demo.clearError();
    clearDemoNotice?.();
    try {
      await login({
        accountType: "STAFF",
        hotelId: mode === "staff" ? hotelId.trim() : "",
        identifier: identifier.trim(),
        password,
        expectedRole: config.expectedRole,
      });
      setPassword("");
      nav("/staff", { replace: true });
    } catch (err) {
      setError(
        err?.status === 401
          ? config.refused
          : safeErrorMessage(err, "Sign in didn't work. Please try again."),
      );
    } finally {
      lock.current = false;
      setSigningIn(false);
    }
  }

  const roleName = account?.role === "ADMIN" ? "an administrator" : "staff";

  return (
    <AuthFrame
      mode={mode}
      aside={!account && !restoring && <DemoInvitation demo={demo} busy={busy} ready={backendReady} />}
    >
      <div className="gk-heading">
        <h1>{config.heading}</h1>
        <p>{config.lead}</p>
      </div>

      {demoNotice?.text && (
        <div className={`pms-banner ${demoNotice.tone === "success" ? "success" : "warn"}`} role="status">
          <span>{demoNotice.text}</span>
        </div>
      )}

      {restoring ? (
        <p role="status">Opening your demo…</p>
      ) : account ? (
        <div className="gk-current">
          <p>
            {roleMismatchWhenSignedIn
              ? `You are already signed in as ${roleName}. ${isDemo ? "End the demo" : "Sign out"} first to use this page.`
              : `You are already signed in as ${roleName}${isDemo ? " in a demo" : ""}.`}
          </p>
          <div className="gk-actions">
            <Link className="gk-submit" to="/staff">
              Open the front desk
            </Link>
            {(roleMismatchWhenSignedIn || isDemo) && (
              <button
                type="button"
                className="gk-second"
                disabled={busy}
                onClick={() => (isDemo ? endDemo() : logout())}
              >
                {isDemo ? "End demo" : "Sign out"}
              </button>
            )}
          </div>
        </div>
      ) : (
        <form onSubmit={submit} noValidate>
          {mode === "staff" && (
            <AuthField
              id="hotel-id"
              name="hotelId"
              label="Hotel ID (leave empty if you have none)"
              icon={Building2}
              autoComplete="organization"
              autoCapitalize="characters"
              spellCheck={false}
              maxLength={20}
              disabled={busy}
              value={hotelId}
              onChange={(e) => setHotelId(e.target.value)}
            />
          )}
          <AuthField
            id={`identifier-${mode}`}
            name="username"
            label={config.idLabel}
            icon={UserRound}
            error={missing.username}
            autoComplete="username"
            autoCapitalize="none"
            spellCheck={false}
            maxLength={254}
            disabled={busy}
            value={identifier}
            onChange={(e) => {
              setIdentifier(e.target.value);
              setMissing((m) => ({ ...m, username: "" }));
            }}
          />
          <AuthField
            id={`password-${mode}`}
            name="password"
            type="password"
            label="Password"
            icon={LockKeyhole}
            error={missing.password}
            autoComplete="current-password"
            maxLength={72}
            disabled={busy}
            value={password}
            onChange={(e) => {
              setPassword(e.target.value);
              setMissing((m) => ({ ...m, password: "" }));
            }}
          />

          {error && (
            <p className="gk-alert" role="alert">
              {error}
            </p>
          )}

          <button className="gk-submit" disabled={busy || !backendReady}>
            {(signingIn || (!backendReady && !isUnavailable)) && <span className="gk-spin" aria-hidden="true" />}
            {signingIn ? "Signing in" : backendReady ? "Sign in" : isUnavailable ? "Not connected" : "Connecting"}
          </button>
          {mode === "staff" ? (
            <p className="gk-help">Your staff credentials are provided by your hotel administrator.</p>
          ) : (
            <p className="gk-help">
              No account yet? <Link to="/signup">Create admin account</Link>
            </p>
          )}
        </form>
      )}
      <ConnectionStatus />
    </AuthFrame>
  );
}
