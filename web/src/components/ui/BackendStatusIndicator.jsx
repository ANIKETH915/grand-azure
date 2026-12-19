import { RefreshCw } from "lucide-react";
import { useBackendReadiness } from "../../context/BackendReadinessContext.jsx";

const STATUS_COPY = {
  checking: "Connecting...",
  waking: "Getting things ready. Please wait.",
  ready: "Ready to use.",
  unavailable: "The service is temporarily unavailable. Please try again.",
};

export function BackendStatusIndicator({ compact = false, className = "" }) {
  const { state, isUnavailable, timedOut, retry } = useBackendReadiness();
  const label = isUnavailable && timedOut
    ? "This is taking longer than expected."
    : STATUS_COPY[state] || STATUS_COPY.checking;

  return (
    <div
      className={`ga-conn-pill ga-conn-${state}${compact ? " ga-conn-compact" : ""}${className ? " " + className : ""}`}
      role="status"
      aria-live="polite"
      aria-atomic="true"
    >
      <span className="ga-conn-dot" aria-hidden="true" />
      <span className="ga-conn-text">{label}</span>
      {isUnavailable && (
        <button
          type="button"
          className="ga-conn-retry"
          onClick={retry}
        >
          <RefreshCw size={12} aria-hidden="true" />
          Retry
        </button>
      )}
    </div>
  );
}
