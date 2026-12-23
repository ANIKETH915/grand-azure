import { RefreshCw } from "lucide-react";
import { CONNECTION_TEXT } from "../../pages/auth/ConnectionStatus.jsx";
import { useBackendReadiness } from "../../context/BackendReadinessContext.jsx";

/** Says something only when there is something to wait for or retry. */
export function BackendStatusIndicator() {
  const { state, isReady, isUnavailable, retry } = useBackendReadiness();

  return (
    <div role="status" aria-live="polite">
      {!isReady && (
        <div className={`ga-conn-pill ga-conn-${state}`}>
          <span className="ga-conn-dot" aria-hidden="true" />
          <span>{CONNECTION_TEXT[state] || CONNECTION_TEXT.checking}</span>
          {isUnavailable && (
            <button type="button" className="ga-conn-retry" onClick={retry}>
              <RefreshCw size={14} aria-hidden="true" /> Try again
            </button>
          )}
        </div>
      )}
    </div>
  );
}
