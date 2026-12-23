import { resolveApiBase } from "./apiClient.js";

export const BACKEND_STATES = Object.freeze({
  CHECKING: "checking",
  WAKING: "waking",
  READY: "ready",
  UNAVAILABLE: "unavailable",
});

export const MAX_WAIT_MS = 180_000;
export const FIRST_RETRY_MS = 1_000;
export const LONGEST_RETRY_MS = 12_000;
export const REQUEST_TIMEOUT_MS = 12_000;

/** Readiness also asks the database, which may be asleep too. So "ready" means that signing in will work. */
export function resolveStatusUrl(apiBase = resolveApiBase()) {
  return String(apiBase || "").replace(/\/+$/, "").replace(/\/api\/v1$/, "") + "/actuator/health/readiness";
}

/** Waits longer after every failed try, and never exactly as long as other visitors do. */
export function retryDelay(attempt, random = Math.random()) {
  return Math.min(LONGEST_RETRY_MS, FIRST_RETRY_MS * 1.7 ** Math.max(0, attempt - 1)) * (0.75 + random / 2);
}

function isValidStatusPayload(data) {
  return Boolean(
    data &&
      typeof data === "object" &&
      !Array.isArray(data) &&
      String(data.status || "").toUpperCase() === "UP"
  );
}

/**
 * Centralized, non-overlapping backend readiness monitor.
 * Stops polling immediately once READY is confirmed and never retries mutations.
 */
export function createBackendHealthMonitor({
  url = resolveStatusUrl(),
  fetchImpl = (...args) => globalThis.fetch(...args),
  now = () => Date.now(),
  setTimer = (fn, ms) => globalThis.setTimeout(fn, ms),
  clearTimer = (id) => globalThis.clearTimeout(id),
  maxWaitMs = MAX_WAIT_MS,
  delayFor = retryDelay,
  isOffline = () => globalThis.navigator?.onLine === false,
  requestTimeoutMs = REQUEST_TIMEOUT_MS,
} = {}) {
  let state = BACKEND_STATES.CHECKING;
  let attempts = 0;
  let startedAt = null;
  let deadlineAt = null;
  let lastError = null;
  let timedOutState = false;
  let inFlight = false;
  let retryTimer = null;
  let abortController = null;
  let timeoutTimer = null;
  let generation = 0;
  const listeners = new Set();

  const snapshot = () => ({
    state,
    isReady: state === BACKEND_STATES.READY,
    isChecking: state === BACKEND_STATES.CHECKING,
    isWaking: state === BACKEND_STATES.WAKING,
    isUnavailable: state === BACKEND_STATES.UNAVAILABLE,
    timedOut: timedOutState,
    attempts,
    elapsedMs: startedAt === null ? 0 : Math.max(0, now() - startedAt),
    lastError,
  });

  function emit() {
    const snap = snapshot();
    for (const listener of listeners) {
      try {
        listener(snap);
      } catch {
        // Ignore subscriber errors so one component cannot break the monitor.
      }
    }
  }

  function clearRetryTimer() {
    if (retryTimer !== null) {
      clearTimer(retryTimer);
      retryTimer = null;
    }
  }

  function clearTimeoutTimer() {
    if (timeoutTimer !== null) {
      clearTimer(timeoutTimer);
      timeoutTimer = null;
    }
  }

  function cancelPending() {
    generation += 1;
    clearRetryTimer();
    clearTimeoutTimer();
    if (abortController) {
      const controller = abortController;
      abortController = null;
      try {
        controller.abort();
      } catch {
        // Ignore abort errors.
      }
    }
    inFlight = false;
  }

  function transitionUnavailable(reason, isTimeout = false) {
    clearRetryTimer();
    clearTimeoutTimer();
    abortController = null;
    inFlight = false;
    state = BACKEND_STATES.UNAVAILABLE;
    timedOutState = isTimeout;
    lastError = reason || (isTimeout
      ? "This is taking longer than expected."
      : "The service is temporarily unavailable. Please try again.");
    emit();
  }

  function scheduleNextAttempt(reason, gen) {
    if (gen !== generation) return;
    const remaining = deadlineAt - now();
    // Without a network the server isn't starting; it just can't be reached.
    if (remaining <= 0 || isOffline()) {
      transitionUnavailable(remaining <= 0 ? "This is taking longer than expected." : "This device is offline.", remaining <= 0);
      return;
    }
    state = BACKEND_STATES.WAKING;
    timedOutState = false;
    lastError = reason || null;
    emit();

    const delay = Math.min(delayFor(attempts), remaining);
    clearRetryTimer();
    retryTimer = setTimer(() => {
      retryTimer = null;
      if (gen !== generation) return;
      if (deadlineAt - now() <= 0) {
        transitionUnavailable("This is taking longer than expected.", true);
        return;
      }
      runAttempt(gen);
    }, delay);
  }

  async function runAttempt(gen) {
    if (gen !== generation || inFlight) return;
    const remaining = deadlineAt - now();
    if (remaining <= 0) {
      transitionUnavailable("This is taking longer than expected.", true);
      return;
    }

    inFlight = true;
    attempts += 1;
    const controller = new AbortController();
    abortController = controller;

    const attemptTimeout = Math.max(1, Math.min(requestTimeoutMs, remaining));
    let timedOut = false;
    timeoutTimer = setTimer(() => {
      timedOut = true;
      if (abortController === controller) {
        controller.abort();
      }
    }, attemptTimeout);

    try {
      const response = await fetchImpl(url, {
        method: "GET",
        headers: { Accept: "application/json" },
        signal: controller.signal,
        credentials: "omit",
        cache: "no-store",
        redirect: "error",
      });

      if (gen !== generation) return;

      if (response.status !== 200) {
        inFlight = false;
        abortController = null;
        clearTimeoutTimer();
        scheduleNextAttempt("The service is temporarily unavailable. Please try again.", gen);
        return;
      }

      const contentType = String(response.headers?.get?.("content-type") || "").toLowerCase();
      if (!contentType.includes("application/json")) {
        inFlight = false;
        abortController = null;
        clearTimeoutTimer();
        scheduleNextAttempt("The service is temporarily unavailable. Please try again.", gen);
        return;
      }

      const data = await response.json();
      if (gen !== generation) return;

      if (!isValidStatusPayload(data)) {
        inFlight = false;
        abortController = null;
        clearTimeoutTimer();
        scheduleNextAttempt("Getting things ready. Please wait.", gen);
        return;
      }

      clearRetryTimer();
      clearTimeoutTimer();
      abortController = null;
      inFlight = false;
      state = BACKEND_STATES.READY;
      timedOutState = false;
      lastError = null;
      emit();
    } catch {
      if (gen !== generation) return;
      inFlight = false;
      abortController = null;
      clearTimeoutTimer();
      const reason = timedOut
        ? "This is taking longer than expected."
        : "The service is temporarily unavailable. Please try again.";
      scheduleNextAttempt(reason, gen);
    }
  }

  function start({ force = false } = {}) {
    if (!force && (state === BACKEND_STATES.READY || inFlight || retryTimer !== null)) {
      return;
    }
    if (force && inFlight) {
      return;
    }
    cancelPending();
    const gen = generation;
    startedAt = now();
    deadlineAt = startedAt + maxWaitMs;
    attempts = 0;
    lastError = null;
    timedOutState = false;
    state = BACKEND_STATES.CHECKING;
    emit();
    runAttempt(gen);
  }

  function retry() {
    if (inFlight) return;
    start({ force: true });
  }

  function reportUnavailable(reason) {
    if (inFlight || retryTimer !== null) return;
    cancelPending();
    const gen = generation;
    startedAt = now();
    deadlineAt = startedAt + maxWaitMs;
    attempts = 0;
    timedOutState = false;
    lastError = reason || "The service is temporarily unavailable. Please try again.";
    state = BACKEND_STATES.WAKING;
    emit();
    runAttempt(gen);
  }

  function subscribe(listener) {
    listeners.add(listener);
    listener(snapshot());
    return () => {
      listeners.delete(listener);
    };
  }

  return {
    getSnapshot: snapshot,
    subscribe,
    start,
    retry,
    reportUnavailable,
    cancelPending,
    getSubscriberCount: () => listeners.size,
  };
}

export const backendHealth = createBackendHealthMonitor();
