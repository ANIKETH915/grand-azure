import { useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { useBackendReadiness } from "../context/BackendReadinessContext.jsx";
import { useSession } from "../context/SessionContext.jsx";
import { safeErrorMessage } from "../services/apiClient.js";

/** Opens a demo hotel as staff or admin. `lock` can be shared with a form so only one request runs at a time. */
export function useDemoLaunch(sharedLock) {
  const { isReady } = useBackendReadiness();
  const { startDemo, clearDemoNotice } = useSession();
  const nav = useNavigate();
  const ownLock = useRef(false);
  const lock = sharedLock || ownLock;
  const [opening, setOpening] = useState("");
  const [error, setError] = useState("");

  async function launch(role) {
    if (lock.current || !isReady) return;
    lock.current = true;
    setOpening(role);
    setError("");
    clearDemoNotice?.();
    try {
      const identity = await startDemo(role);
      if (identity) nav("/staff", { replace: true });
    } catch (err) {
      setError(safeErrorMessage(err, "Could not start a demo session right now. Please try again."));
    } finally {
      lock.current = false;
      setOpening("");
    }
  }

  return { launch, opening, error, clearError: () => setError("") };
}
