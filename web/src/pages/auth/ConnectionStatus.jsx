import { RefreshCw } from "lucide-react";
import { useBackendReadiness } from "../../context/BackendReadinessContext.jsx";

export const CONNECTION_TEXT = {
  checking: "Connecting to Grand Azure...",
  waking: "The hotel management server is starting. This may take a moment.",
  ready: "Connection established. You can continue.",
  unavailable: "The server is temporarily unavailable. Please try again.",
};

/** The foot of the key card: whether the hotel system can be used right now. */
export function ConnectionStatus() {
  const { state, isUnavailable, retry } = useBackendReadiness();
  return (
    <div className={`gk-status is-${state}`}>
      <span className="gk-status-dot" aria-hidden="true" />
      <span role="status">{CONNECTION_TEXT[state] || CONNECTION_TEXT.checking}</span>
      {isUnavailable && (
        <button type="button" onClick={retry}>
          <RefreshCw size={14} aria-hidden="true" /> Try again
        </button>
      )}
    </div>
  );
}
