import { createContext, useContext, useState, useEffect, useCallback, useMemo, useRef } from "react";
import { ApiError, request } from "../services/apiClient.js";
import { useBackendReadiness } from "./BackendReadinessContext.jsx";

function isBackendUnavailableError(err) {
  return err?.status === 0 || err?.status === 502 || err?.status === 503 || err?.status === 504;
}

const Session = createContext(null);
const DEMO_STORAGE_KEY = "grandazure.demo.session";
const DEMO_EVENT_KEY = "grandazure.demo.event";
const JWT_PATTERN = /^[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$/;

export const SAMPLE_RECORD_DEFAULT_LABEL = "Sample record \u2014 added for viewing purposes.";
export const DEMO_WORKSPACE_NOTICE =
  "This is a temporary demo workspace. A few sample records have been added for viewing purposes. You can create and manage your own records. All demo data will be automatically deleted when your session ends.";

function readStoredDemoToken() {
  try {
    const raw = window.localStorage.getItem(DEMO_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    return typeof parsed?.token === "string" && JWT_PATTERN.test(parsed.token) ? parsed.token : null;
  } catch {
    return null;
  }
}

function writeStoredDemoToken(token) {
  try {
    window.localStorage.setItem(DEMO_STORAGE_KEY, JSON.stringify({ token }));
  } catch {
    // Ignore storage quota / privacy mode errors; in-memory session remains active.
  }
}

function clearStoredDemoToken(reasonCode = "") {
  try {
    window.localStorage.removeItem(DEMO_STORAGE_KEY);
    if (reasonCode) {
      window.localStorage.setItem(DEMO_EVENT_KEY, JSON.stringify({ reason: reasonCode, at: Date.now() }));
      window.localStorage.removeItem(DEMO_EVENT_KEY);
    }
  } catch {
    // Ignore storage unavailability.
  }
}

function parseSampleMetadata(payload) {
  const toSet = (arr) => new Set(Array.isArray(arr) ? arr.map((x) => Number(x)).filter(Number.isFinite) : []);
  return {
    label: typeof payload?.label === "string" && payload.label.trim() ? payload.label : SAMPLE_RECORD_DEFAULT_LABEL,
    sets: {
      rooms: toSet(payload?.rooms),
      guests: toSet(payload?.guests),
      bookings: toSet(payload?.bookings),
      folios: toSet(payload?.folios),
      payments: toSet(payload?.payments),
      invoices: toSet(payload?.invoices),
      services: toSet(payload?.services),
    },
  };
}

export function SessionProvider({ children }) {
  const { isReady: backendReady, isUnavailable: backendUnavailable, reportUnavailable } = useBackendReadiness();
  const [session, setSession] = useState(null);
  const [samples, setSamples] = useState(null);
  const [restoring, setRestoring] = useState(() => Boolean(readStoredDemoToken()));
  const [demoNotice, setDemoNotice] = useState(null);

  const sessionRef = useRef(null);
  const epochRef = useRef(0);
  const demoLockRef = useRef(false);
  const restoredAttemptedRef = useRef(false);

  const commitSession = useCallback((nextSession, nextSamples = null) => {
    sessionRef.current = nextSession;
    setSession(nextSession);
    setSamples(nextSamples);
  }, []);

  const clearDemoLocal = useCallback((reasonCode = "", notice = null) => {
    epochRef.current += 1;
    clearStoredDemoToken(reasonCode);
    sessionRef.current = null;
    setSession(null);
    setSamples(null);
    if (notice) setDemoNotice(notice);
  }, []);

  const hydrateDemoToken = useCallback(async (token, epoch, signal) => {
    const [wsInfo, identity, sampleData] = await Promise.all([
      request("/demo/me", { token, mode: "demo", signal }),
      request("/demo/auth/me", { token, mode: "demo", signal }),
      request("/demo/samples", { token, mode: "demo", signal }),
    ]);
    if (epoch !== epochRef.current || signal?.aborted) return false;
    const expiresAt = Date.parse(wsInfo?.expiresAt);
    const createdAt = Date.parse(wsInfo?.createdAt);
    if (
      !wsInfo?.workspaceId ||
      !["ADMIN", "STAFF"].includes(wsInfo?.role) ||
      !["ADMIN", "STAFF"].includes(identity?.role) ||
      identity.role !== wsInfo.role ||
      !Number.isFinite(expiresAt) ||
      expiresAt <= Date.now()
    ) {
      throw new ApiError(401, "Your demo session is no longer valid.");
    }
    commitSession(
      {
        token,
        account: identity,
        mode: "demo",
        workspaceId: String(wsInfo.workspaceId),
        createdAt: Number.isFinite(createdAt) ? createdAt : null,
        expiresAt,
        epoch,
      },
      parseSampleMetadata(sampleData)
    );
    return true;
  }, [commitSession]);

  // Restore any existing demo token once the backend is ready and verify it against GET /api/v1/demo/me (never trust storage alone).
  useEffect(() => {
    const storedToken = readStoredDemoToken();
    if (!storedToken) {
      setRestoring(false);
      return;
    }
    if (backendUnavailable) {
      setRestoring(false);
      return;
    }
    if (!backendReady || restoredAttemptedRef.current) {
      return;
    }
    restoredAttemptedRef.current = true;
    setRestoring(true);
    const controller = new AbortController();
    const epoch = ++epochRef.current;
    hydrateDemoToken(storedToken, epoch, controller.signal)
      .catch((err) => {
        if (controller.signal.aborted || epoch !== epochRef.current) return;
        if (isBackendUnavailableError(err)) {
          restoredAttemptedRef.current = false;
          reportUnavailable(err.message);
          return;
        }
        clearDemoLocal("", {
          tone: "warn",
          text:
            err?.status === 404
              ? "Live demo mode is disabled on this server."
              : "Your previous demo session has expired or ended. Start a fresh demo session to continue.",
        });
      })
      .finally(() => {
        if (!controller.signal.aborted) setRestoring(false);
      });
    return () => {
      controller.abort();
    };
  }, [backendReady, backendUnavailable, hydrateDemoToken, clearDemoLocal, reportUnavailable]);

  // Synchronize demo lifecycle across multiple browser tabs.
  useEffect(() => {
    function onStorage(e) {
      if (e.key === DEMO_EVENT_KEY && e.newValue) {
        try {
          const evt = JSON.parse(e.newValue);
          if (sessionRef.current?.mode === "demo") {
            epochRef.current += 1;
            commitSession(null, null);
            setDemoNotice({
              tone: evt.reason === "expired" ? "warn" : "info",
              text:
                evt.reason === "expired"
                  ? "Your demo session expired and the temporary workspace was closed."
                  : "Your demo session ended in another browser tab.",
            });
          }
        } catch {
          // Ignore malformed event.
        }
        return;
      }
      if (e.key === DEMO_STORAGE_KEY) {
        if (!e.newValue) {
          if (sessionRef.current?.mode === "demo") {
            epochRef.current += 1;
            commitSession(null, null);
          }
        } else if (sessionRef.current?.mode !== "private") {
          const token = readStoredDemoToken();
          if (token && token !== sessionRef.current?.token) {
            const epoch = ++epochRef.current;
            hydrateDemoToken(token, epoch).catch(() => {
              if (epoch === epochRef.current) {
                epochRef.current += 1;
                commitSession(null, null);
              }
            });
          }
        }
      }
    }
    window.addEventListener("storage", onStorage);
    return () => window.removeEventListener("storage", onStorage);
  }, [commitSession, hydrateDemoToken]);

  const endDemo = useCallback(
    async ({ expired = false } = {}) => {
      if (demoLockRef.current && !expired) return;
      demoLockRef.current = true;
      const current = sessionRef.current;
      epochRef.current += 1;
      clearStoredDemoToken(expired ? "expired" : "ended");
      commitSession(null, null);

      try {
        if (expired) {
          setDemoNotice({
            tone: "warn",
            text: "Your 2-hour demo session has expired. Temporary workspace data is scheduled for automatic backend cleanup, and you can start a fresh demo session anytime.",
          });
          return;
        }
        if (current?.mode === "demo" && current.token) {
          await request("/demo/session", {
            method: "DELETE",
            mode: "demo",
            token: current.token,
          });
        }
        setDemoNotice({
          tone: "success",
          text: "Your demo session has ended and temporary workspace data has been deleted. You can start a fresh session anytime.",
        });
      } catch (err) {
        if (err?.status === 401) {
          setDemoNotice({
            tone: "info",
            text: "Your demo session had already expired or ended. Any remaining workspace data is handled by automatic backend cleanup.",
          });
        } else {
          setDemoNotice({
            tone: "warn",
            text: "Session closed locally, but immediate server-side deletion could not be confirmed. Remaining temporary workspace data will be cleaned up automatically after expiration.",
          });
        }
      } finally {
        demoLockRef.current = false;
      }
    },
    [commitSession]
  );

  // Authoritative expiration watcher (handles timer completion and sleep/background tab wake-up).
  useEffect(() => {
    if (!session) return;
    const handleExpiry = () => {
      if (sessionRef.current !== session) return;
      if (session.mode === "demo") {
        endDemo({ expired: true });
      } else {
        epochRef.current += 1;
        commitSession(null, null);
      }
    };
    const msRemaining = session.expiresAt - Date.now();
    if (msRemaining <= 0) {
      handleExpiry();
      return;
    }
    const timer = setTimeout(handleExpiry, msRemaining);
    const onWake = () => {
      if (!document.hidden && Date.now() >= session.expiresAt) {
        handleExpiry();
      }
    };
    document.addEventListener("visibilitychange", onWake);
    window.addEventListener("focus", onWake);
    return () => {
      clearTimeout(timer);
      document.removeEventListener("visibilitychange", onWake);
      window.removeEventListener("focus", onWake);
    };
  }, [session, endDemo, commitSession]);

  /** Signs in, or opens a new hotel, and starts the session the server answers with. */
  const enter = useCallback(
    async (path, body, expectedRole) => {
      let data;
      try {
        // Longer than other calls: a server that has just woken up is slow to check a password.
        data = await request(path, { method: "POST", mode: "private", body, timeout: 45000 });
      } catch (err) {
        if (isBackendUnavailableError(err)) {
          reportUnavailable(err.message);
        }
        throw err;
      }
      if (
        typeof data.accessToken !== "string" ||
        data.tokenType !== "Bearer" ||
        !Number.isFinite(data.expiresIn) ||
        data.expiresIn <= 0 ||
        !["ADMIN", "STAFF"].includes(data.account?.role)
      ) {
        throw new Error("Unexpected sign-in response.");
      }
      if (expectedRole && data.account.role !== expectedRole) {
        throw new ApiError(
          403,
          expectedRole === "ADMIN"
            ? "This sign-in page is for hotel administrators only. Use Staff sign in for staff accounts."
            : "This sign-in page is for hotel staff only. Use Administrator sign in instead."
        );
      }
      const epoch = ++epochRef.current;
      clearStoredDemoToken("");
      setDemoNotice(null);
      commitSession(
        {
          token: data.accessToken,
          account: data.account,
          mode: "private",
          workspaceId: null,
          createdAt: Date.now(),
          expiresAt: Date.now() + Math.min(data.expiresIn, 900) * 1000,
          epoch,
        },
        null
      );
      return data.account;
    },
    [commitSession, reportUnavailable]
  );

  const login = useCallback(
    ({ expectedRole, ...credentials }) => enter("/auth/login", { ...credentials, accountType: "STAFF" }, expectedRole),
    [enter]
  );
  const register = useCallback((form) => enter("/auth/register", form, "ADMIN"), [enter]);

  const startDemo = useCallback(
    async (role) => {
      if (role !== "ADMIN" && role !== "STAFF") {
        throw new Error("Invalid demo role requested.");
      }
      if (demoLockRef.current) return null;
      demoLockRef.current = true;
      const epoch = ++epochRef.current;
      clearStoredDemoToken("");
      commitSession(null, null);
      setDemoNotice(null);
      try {
        const result = await request("/demo/session", {
          method: "POST",
          mode: "demo",
          body: { role },
          timeout: 45000,
        });
        if (epoch !== epochRef.current) return null;
        const ws = result?.workspace;
        const expiresAt = Date.parse(ws?.expiresAt);
        const createdAt = Date.parse(ws?.createdAt);
        if (
          typeof result?.accessToken !== "string" ||
          !JWT_PATTERN.test(result.accessToken) ||
          result.tokenType !== "Bearer" ||
          !ws?.workspaceId ||
          ws.role !== role ||
          !Number.isFinite(expiresAt) ||
          expiresAt <= Date.now()
        ) {
          throw new Error("Unexpected demo session response from server.");
        }
        const [identity, sampleData] = await Promise.all([
          request("/demo/auth/me", { token: result.accessToken, mode: "demo" }),
          request("/demo/samples", { token: result.accessToken, mode: "demo" }),
        ]);
        if (epoch !== epochRef.current) {
          // Another session superseded this creation before hydration completed; clean up silently.
          request("/demo/session", { method: "DELETE", mode: "demo", token: result.accessToken }).catch(() => {});
          return null;
        }
        if (!["ADMIN", "STAFF"].includes(identity?.role) || identity.role !== role) {
          throw new Error("Demo account verification failed.");
        }
        writeStoredDemoToken(result.accessToken);
        commitSession(
          {
            token: result.accessToken,
            account: identity,
            mode: "demo",
            workspaceId: String(ws.workspaceId),
            createdAt: Number.isFinite(createdAt) ? createdAt : Date.now(),
            expiresAt,
            epoch,
          },
          parseSampleMetadata(sampleData)
        );
        return identity;
      } catch (err) {
        if (isBackendUnavailableError(err)) {
          reportUnavailable(err.message);
        }
        throw err;
      } finally {
        demoLockRef.current = false;
      }
    },
    [commitSession, reportUnavailable]
  );

  const logout = useCallback(() => {
    if (sessionRef.current?.mode === "demo") {
      return endDemo({ expired: false });
    }
    epochRef.current += 1;
    commitSession(null, null);
  }, [endDemo, commitSession]);

  const call = useCallback(
    async (path, options = {}) => {
      const current = sessionRef.current;
      const callEpoch = current?.epoch ?? -1;
      if (!current || Date.now() >= current.expiresAt) {
        if (current?.mode === "demo") {
          endDemo({ expired: true });
        } else {
          epochRef.current += 1;
          commitSession(null, null);
        }
        throw new ApiError(401, "Your session has expired. Please sign in again.");
      }
      try {
        const result = await request(path, {
          ...options,
          token: current.token,
          mode: current.mode,
        });
        if (callEpoch !== epochRef.current) {
          throw new ApiError(0, "Session changed.");
        }
        return result;
      } catch (e) {
        if (isBackendUnavailableError(e) && callEpoch === epochRef.current && e?.message !== "Session changed.") {
          reportUnavailable(e.message);
        }
        if (e?.status === 401 && callEpoch === epochRef.current) {
          if (current.mode === "demo") {
            endDemo({ expired: true });
          } else {
            epochRef.current += 1;
            commitSession(null, null);
          }
        }
        throw e;
      }
    },
    [endDemo, commitSession, reportUnavailable]
  );

  const isSample = useCallback(
    (kind, id) => {
      if (session?.mode !== "demo" || !samples?.sets || id === null || id === undefined || id === "") {
        return false;
      }
      const n = Number(id);
      return Number.isFinite(n) && n > 0 && Boolean(samples.sets[kind]?.has(n));
    },
    [session?.mode, samples]
  );

  const sessionKey = session
    ? `${session.mode}:${session.workspaceId || "private"}:${session.account?.subject || ""}:${session.epoch}`
    : "anon";

  const value = useMemo(
    () => ({
      account: session?.account ?? null,
      mode: session?.mode ?? null,
      isDemo: session?.mode === "demo",
      workspaceId: session?.workspaceId ?? null,
      createdAt: session?.createdAt ?? null,
      expiresAt: session?.expiresAt ?? null,
      sessionKey,
      restoring,
      demoNotice,
      clearDemoNotice: () => setDemoNotice(null),
      samples,
      sampleLabel: samples?.label || SAMPLE_RECORD_DEFAULT_LABEL,
      isSample,
      login,
      register,
      startDemo,
      endDemo,
      logout,
      call,
    }),
    [session, sessionKey, restoring, demoNotice, samples, isSample, login, register, startDemo, endDemo, logout, call]
  );

  return <Session.Provider value={value}>{children}</Session.Provider>;
}

export const useSession = () => useContext(Session);
