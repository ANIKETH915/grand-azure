import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { Building2, LockKeyhole, Mail, MapPin, Phone, UserRound } from "lucide-react";
import { AuthField, focusFirstError } from "./AuthField.jsx";
import { AuthFrame } from "./AuthFrame.jsx";
import { ConnectionStatus } from "./ConnectionStatus.jsx";
import { Crest } from "../../components/brand/Crest.jsx";
import { useBackendReadiness } from "../../context/BackendReadinessContext.jsx";
import { useSession } from "../../context/SessionContext.jsx";
import { safeErrorMessage } from "../../services/apiClient.js";

const FIELDS = [
  { name: "fullName", label: "Full name", icon: UserRound, maxLength: 120, autoComplete: "name" },
  { name: "email", label: "Email", icon: Mail, type: "email", maxLength: 254, autoComplete: "email" },
  { name: "hotelName", label: "Hotel name", icon: Building2, maxLength: 120, autoComplete: "organization" },
  { name: "phone", label: "Phone (optional)", icon: Phone, type: "tel", maxLength: 32, autoComplete: "tel" },
  { name: "location", label: "Hotel address", icon: MapPin, maxLength: 255, autoComplete: "street-address", wide: true },
  { name: "password", label: "Password", icon: LockKeyhole, type: "password", maxLength: 72, autoComplete: "new-password" },
  { name: "confirmPassword", label: "Password again", icon: LockKeyhole, type: "password", maxLength: 72, autoComplete: "new-password" },
];
const EMPTY = Object.fromEntries(FIELDS.map((f) => [f.name, ""]));

/** Tells people early. The server checks everything again and has the last word. */
export function checkRegistration(v) {
  const { password } = v;
  return {
    fullName: v.fullName.trim() ? "" : "Enter your full name",
    email: /^[^\s@]+@[^\s@.]+(\.[^\s@.]+)+$/.test(v.email.trim()) ? "" : "Enter a valid email address",
    hotelName: v.hotelName.trim() ? "" : "Enter the hotel's name",
    phone: !v.phone.trim() || /^\+?[0-9 ()./-]{5,31}$/.test(v.phone.trim()) ? "" : "Check this phone number",
    location: v.location.trim() ? "" : "Enter where the hotel is",
    password:
      [...password].length < 12
        ? "Use at least 12 characters"
        : new TextEncoder().encode(password).length > 72
          ? "This password is too long"
          : new Set(password).size < 5
            ? "Too easy to guess. Mix in more characters"
            : "",
    confirmPassword: v.confirmPassword === password ? "" : "The two passwords don't match",
  };
}

/** Opens a new hotel with its first administrator, who is signed in straight away. */
export default function SignUpPage() {
  const { isReady, isUnavailable } = useBackendReadiness();
  const { account, isDemo, register, endDemo, logout } = useSession();
  const [values, setValues] = useState(EMPTY);
  const [errors, setErrors] = useState({});
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [made, setMade] = useState(null);
  const lock = useRef(false);
  const heading = useRef(null);

  useEffect(() => {
    if (made) heading.current?.focus();
  }, [made]);

  async function submit(e) {
    e.preventDefault();
    if (lock.current || !isReady) return;
    const found = checkRegistration(values);
    setErrors(found);
    setError("");
    if (Object.values(found).some(Boolean)) return focusFirstError(e.currentTarget, found);
    lock.current = true;
    setBusy(true);
    try {
      const created = await register({ ...values, phone: values.phone.trim() || null });
      setValues(EMPTY);
      setMade(created);
    } catch (err) {
      setError(
        [0, 502, 503, 504].includes(err?.status)
          ? "We couldn't confirm that your hotel was created. Try signing in with this email before you register again."
          : safeErrorMessage(err, "Your account wasn't created. Please try again."),
      );
    } finally {
      lock.current = false;
      setBusy(false);
    }
  }

  const words = made
    ? ["Your hotel is ready", `${made.hotelName} is empty and yours to set up.`]
    : ["Create admin account", "Open your own hotel on Grand Azure."];

  return (
    <AuthFrame
      mode="new"
      aside={
        <aside className="gk-invite gk-steps" aria-labelledby="next-heading">
          <span className="gk-seal" aria-hidden="true">
            <Crest size={46} />
          </span>
          <h2 id="next-heading">What happens next</h2>
          <ol>
            <li>You get a hotel of your own. No other hotel can see it.</li>
            <li>You set the room tax and add rooms with their prices.</li>
            <li>You create your staff's accounts and give them out.</li>
          </ol>
          <p className="gk-invite-foot">
            {made ? "Only you can add staff." : <>Have an account? <Link to="/admin/login">Sign in</Link></>}
          </p>
        </aside>
      }
    >
      <div className="gk-heading">
        <h1 ref={heading} tabIndex={-1}>
          {words[0]}
        </h1>
        <p>{words[1]}</p>
      </div>
      {made ? (
        <div className="gk-current">
          <p>Your hotel ID is</p>
          <p className="gk-code">{made.hotelId}</p>
          <p className="gk-help">Staff type it when they sign in. You sign in with your email address. You can find the ID again under Staff accounts.</p>
          <Link className="gk-submit" to="/staff">
            Set up my hotel
          </Link>
        </div>
      ) : account && !busy ? (
        <div className="gk-current">
          <p>{isDemo ? "You are in a demo. End it first to create your own hotel." : "You are already signed in. Sign out first to create another hotel."}</p>
          <div className="gk-actions">
            <Link className="gk-submit" to="/staff">
              Go back to it
            </Link>
            <button type="button" className="gk-second" onClick={() => (isDemo ? endDemo() : logout())}>
              {isDemo ? "End demo" : "Sign out"}
            </button>
          </div>
        </div>
      ) : (
        <form onSubmit={submit} noValidate className="gk-signup">
          {FIELDS.map(({ name, wide, ...field }) => (
            <div key={name} className={wide ? "is-wide" : ""}>
              <AuthField
                id={`signup-${name}`}
                name={name}
                error={errors[name]}
                disabled={busy}
                {...field}
                value={values[name]}
                onChange={(e) => {
                  setValues((v) => ({ ...v, [name]: e.target.value }));
                  setErrors((x) => ({ ...x, [name]: "" }));
                }}
              />
            </div>
          ))}
          {error && (
            <p className="gk-alert is-wide" role="alert">
              {error}
            </p>
          )}
          <button className="gk-submit is-wide" disabled={busy || !isReady}>
            {(busy || (!isReady && !isUnavailable)) && <span className="gk-spin" aria-hidden="true" />}
            {busy ? "Creating your hotel" : isReady ? "Create account" : isUnavailable ? "Not connected" : "Connecting"}
          </button>
        </form>
      )}
      <ConnectionStatus />
    </AuthFrame>
  );
}
