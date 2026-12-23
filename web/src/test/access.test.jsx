import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import App from "../App.jsx";
import { randomPassword } from "../components/admin/StaffDirectory.jsx";
import { createBackendHealthMonitor, retryDelay } from "../services/backendHealth.js";

const json = (status, body) => new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
const account = { role: "ADMIN", fullName: "Asha", subject: "hotel:x:staff:1", hotelId: "SEAV1234", hotelName: "Sea View", username: "admin" };
let answers;
const sent = (path) => fetch.mock.calls.filter(([url]) => url.endsWith(path));
const open = (path) => render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>);
const type = (label, value) => fireEvent.change(screen.getByLabelText(label), { target: { value } });

beforeEach(() => {
  answers = { "/actuator/health/readiness": () => json(200, { status: "UP" }) };
  vi.stubGlobal("localStorage", { getItem: () => null, setItem: () => {}, removeItem: () => {} });
  vi.stubGlobal("matchMedia", () => ({ matches: false, addEventListener() {}, removeEventListener() {} }));
  vi.stubGlobal("fetch", vi.fn(async (url) => (answers[url.replace("/api/v1", "")] || (() => json(404, {})))()));
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

test("a visitor opens a hotel once and is told its hotel ID", async () => {
  let finish;
  answers["/auth/register"] = () => new Promise((done) => (finish = () => done(json(201, { accessToken: "a.b.c", tokenType: "Bearer", expiresIn: 900, account }))));
  open("/signup");
  const button = await screen.findByRole("button", { name: "Create account" });
  fireEvent.click(button);
  screen.getByText("Enter your full name");
  expect(sent("/auth/register")).toHaveLength(0);
  type("Full name", "Asha");
  type("Email", "asha@example.test");
  type("Hotel name", "Sea View");
  type("Hotel address", "Goa");
  type("Password", "Long-enough-1");
  type("Password again", "Long-enough-2");
  fireEvent.click(button);
  screen.getByText("The two passwords don't match");
  type("Password again", "Long-enough-1");
  fireEvent.click(button);
  fireEvent.submit(button.form);
  await waitFor(() => expect(sent("/auth/register")).toHaveLength(1));
  expect(Object.keys(JSON.parse(sent("/auth/register")[0][1].body)).sort()).toEqual(["confirmPassword", "email", "fullName", "hotelName", "location", "password", "phone"]);
  finish();
  await screen.findByText("SEAV1234");
});

test("staff sign in with hotel ID and staff ID, and cannot ask for an account", async () => {
  answers["/auth/login"] = () => json(401, {});
  open("/staff/login");
  await screen.findByRole("button", { name: "Sign in" });
  screen.getByText("Your staff credentials are provided by your hotel administrator.");
  expect(screen.getByRole("main").textContent).not.toMatch(/sign up|request|create/i);
  screen.getByRole("button", { name: "Demo as staff" });
  screen.getByRole("button", { name: "Demo as admin" });
  type(/Hotel ID/, "seav1234");
  type("Staff ID", "desk");
  type("Password", "wrong");
  fireEvent.click(screen.getByRole("button", { name: "Sign in" }));
  await screen.findByText(/Those details don't match/);
  expect(JSON.parse(sent("/auth/login")[0][1].body)).toMatchObject({ hotelId: "seav1234", identifier: "desk" });
  // A wrong password is not a server that is starting.
  screen.getByText("Connection established. You can continue.");
});

test("waits for a starting server with growing pauses, asks once at a time and gives up", async () => {
  vi.useFakeTimers();
  let running = 0, most = 0;
  const ask = vi.fn(async () => {
    most = Math.max(most, ++running);
    await new Promise((r) => setTimeout(r, 100));
    running--;
    return json(503, {});
  });
  const monitor = createBackendHealthMonitor({ url: "/x", fetchImpl: ask, maxWaitMs: 60_000, isOffline: () => false });
  monitor.start();
  monitor.start();
  await vi.advanceTimersByTimeAsync(3000);
  expect(monitor.getSnapshot().isWaking).toBe(true);
  await vi.advanceTimersByTimeAsync(60_000);
  expect(monitor.getSnapshot().isUnavailable).toBe(true);
  expect(most).toBe(1);
  expect(ask.mock.calls.length).toBeLessThan(14);
  const before = ask.mock.calls.length;
  await vi.advanceTimersByTimeAsync(60_000);
  expect(ask.mock.calls.length).toBe(before);
  expect(retryDelay(1, 0)).toBeLessThan(retryDelay(4, 0));
  expect(retryDelay(50, 1)).toBeLessThanOrEqual(15_000);
  vi.useRealTimers();
});

test("made-up passwords are long and never repeat", () => {
  const many = new Set(Array.from({ length: 200 }, randomPassword));
  expect(many.size).toBe(200);
  for (const p of many) expect(p).toMatch(/^([a-zA-Z2-9]{4}-){3}[a-zA-Z2-9]{4}$/);
});
