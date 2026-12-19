import { createContext, useContext, useEffect, useMemo, useRef, useState } from "react";
import { backendHealth } from "../services/backendHealth.js";

const BackendReadinessContext = createContext(null);

export function BackendReadinessProvider({ children, monitor = backendHealth }) {
  const [status, setStatus] = useState(() => monitor.getSnapshot());
  const cleanupTimerRef = useRef(null);

  useEffect(() => {
    // Cancel any deferred unmount cleanup (handles React StrictMode double-mount without duplicate requests).
    if (cleanupTimerRef.current !== null) {
      clearTimeout(cleanupTimerRef.current);
      cleanupTimerRef.current = null;
    }

    const unsubscribe = monitor.subscribe(setStatus);
    monitor.start();

    const onPageHide = () => {
      monitor.cancelPending();
    };
    window.addEventListener("pagehide", onPageHide);

    return () => {
      window.removeEventListener("pagehide", onPageHide);
      unsubscribe();
      cleanupTimerRef.current = setTimeout(() => {
        cleanupTimerRef.current = null;
        if (monitor.getSubscriberCount() === 0) {
          monitor.cancelPending();
        }
      }, 0);
    };
  }, [monitor]);

  const value = useMemo(
    () => ({
      ...status,
      retry: () => monitor.retry(),
      reportUnavailable: (reason) => monitor.reportUnavailable(reason),
    }),
    [status, monitor]
  );

  return (
    <BackendReadinessContext.Provider value={value}>
      {children}
    </BackendReadinessContext.Provider>
  );
}

export function useBackendReadiness() {
  const ctx = useContext(BackendReadinessContext);
  if (!ctx) {
    throw new Error("useBackendReadiness must be used within BackendReadinessProvider");
  }
  return ctx;
}
