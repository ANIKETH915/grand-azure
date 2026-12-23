import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { act, cleanup, render, screen, waitFor } from "@testing-library/react";
import { request, resolveApiBase, resolveRequestPath } from "../services/apiClient.js";
import { SessionProvider, useSession } from "../context/SessionContext.jsx";

vi.mock("../context/BackendReadinessContext.jsx", () => ({
  useBackendReadiness: () => ({ isReady: true, isUnavailable: false, status: "ready", reportUnavailable: () => {} }),
}));

const json = (status, body) => new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
const signedIn = (role = "STAFF", expiresIn = 900) =>
  json(200, { accessToken: "a.b.c", tokenType: "Bearer", expiresIn, account: { role, fullName: "Test", subject: "staff:1" } });

const stored = new Map();
let session;
function Probe() {
  session = useSession();
  return <p>{session.account ? "in as " + session.account.role : "signed out"}</p>;
}
const open = () =>
  render(
    <SessionProvider>
      <Probe />
    </SessionProvider>
  );

beforeEach(() => {
  stored.clear();
  vi.stubGlobal("localStorage", { getItem: (k) => stored.get(k) ?? null, setItem: (k, v) => stored.set(k, v), removeItem: (k) => stored.delete(k) });
  vi.stubGlobal("fetch", vi.fn());
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

test("signs in, sends the token with each call and keeps nothing in the browser", async () => {
  open();
  fetch.mockResolvedValueOnce(signedIn());
  await act(() => session.login({ identifier: "desk", password: "secret", expectedRole: "STAFF" }));
  screen.getByText("in as STAFF");
  fetch.mockResolvedValueOnce(json(200, []));
  await act(() => session.call("/rooms"));
  const [url, options] = fetch.mock.lastCall;
  expect(url).toBe("/api/v1/rooms");
  expect(options.headers.Authorization).toBe("Bearer a.b.c");
  expect(stored.size).toBe(0);
});

test("a staff account cannot come in through the administrator's door", async () => {
  open();
  fetch.mockResolvedValueOnce(signedIn("STAFF"));
  await expect(act(() => session.login({ identifier: "desk", password: "secret", expectedRole: "ADMIN" }))).rejects.toThrow(/administrators only/);
  screen.getByText("signed out");
});

test("signs out when the server ends the session", async () => {
  open();
  fetch.mockResolvedValueOnce(signedIn());
  await act(() => session.login({ identifier: "desk", password: "secret" }));
  fetch.mockResolvedValueOnce(json(401, {}));
  await act(() => session.call("/rooms").catch(() => {}));
  await waitFor(() => screen.getByText("signed out"));
});

test("signs out when the session runs out of time", async () => {
  vi.useFakeTimers();
  open();
  fetch.mockResolvedValueOnce(signedIn("STAFF", 5));
  await act(() => session.login({ identifier: "desk", password: "secret" }));
  screen.getByText("in as STAFF");
  await act(() => vi.advanceTimersByTimeAsync(5100));
  screen.getByText("signed out");
});

test("a server problem does not sign anyone out", async () => {
  open();
  fetch.mockResolvedValueOnce(signedIn());
  await act(() => session.login({ identifier: "desk", password: "secret" }));
  fetch.mockResolvedValueOnce(json(503, {}));
  await act(() => session.call("/rooms").catch(() => {}));
  screen.getByText("in as STAFF");
});

test("shows the server's short reason, and never its internal errors", async () => {
  fetch.mockResolvedValueOnce(json(409, { error: "The room is already booked for these dates." }));
  await expect(request("/bookings", { method: "POST", body: {} })).rejects.toThrow("already booked");
  fetch.mockResolvedValueOnce(json(500, { error: "PSQLException at line 4" }));
  await expect(request("/bookings")).rejects.toThrow("Something went wrong");
  fetch.mockRejectedValueOnce(new TypeError("Failed to fetch"));
  await expect(request("/bookings")).rejects.toMatchObject({ status: 0 });
});

test("only secure server addresses are used, and demo calls stay in the demo", () => {
  expect(resolveApiBase("https://hotel.example")).toBe("https://hotel.example/api/v1");
  expect(() => resolveApiBase("http://hotel.example")).toThrow();
  expect(resolveRequestPath("/bookings/4/check-in", "demo")).toBe("/demo/bookings/4/check-in");
  expect(resolveRequestPath("/staff/3/active", "demo")).toBe("/demo/staff/3/active");
  expect(() => resolveRequestPath("/auth/password", "demo")).toThrow();
  expect(() => resolveRequestPath("/demo/rooms", "private")).toThrow();
});
