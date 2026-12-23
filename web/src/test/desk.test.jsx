import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { act, cleanup, fireEvent, render, renderHook, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { useBillingAction } from "../hooks/useBilling.js";
import { useFrontDesk } from "../hooks/useFrontDesk.js";
import { ReportsWorkspace } from "../components/admin/ReportsWorkspace.jsx";
import { StaffDirectory } from "../components/admin/StaffDirectory.jsx";
import { PricesWorkspace } from "../components/admin/PricesWorkspace.jsx";
import { RoomsWorkspace } from "../components/rooms/RoomsWorkspace.jsx";
import { buckets } from "../components/admin/MoneyChart.jsx";
import { csv } from "../utils/reportExport.js";
import { addDays, hotelToday } from "../utils/stay.js";

const call = vi.fn();
vi.mock("../context/SessionContext.jsx", () => {
  const value = { call: (...a) => call(...a), account: { role: "ADMIN" }, isSample: () => false };
  return { useSession: () => value };
});

const today = hotelToday();
beforeEach(() => {
  call.mockReset();
  window.matchMedia = () => ({ matches: false, addEventListener() {}, removeEventListener() {} });
  HTMLDialogElement.prototype.showModal ??= function () {
    this.open = true;
  };
  HTMLDialogElement.prototype.close ??= function () {
    this.open = false;
  };
});
afterEach(cleanup);

test("a payment tried again after a lost answer keeps its request number", async () => {
  const { result } = renderHook(() => useBillingAction(() => {}));
  act(() => result.current.begin());
  call.mockRejectedValueOnce(new Error("Unable to connect"));
  await act(() => result.current.post("payment", { amount: "10" }, "Saved."));
  expect(result.current.error).toBe("Unable to connect");
  call.mockResolvedValue({ saved: true, businessDate: today });
  await act(() => result.current.post("payment", { amount: "10" }, "Saved."));
  await act(() => result.current.post("payment", { amount: "10" }, "Saved."));
  const ids = call.mock.calls.map(([, options]) => options.body.requestId);
  expect(ids[1]).toBe(ids[0]);
  expect(ids[2]).not.toBe(ids[1]);
  expect(result.current.notice).toBe("Saved.");
});

test("pressing twice sends a payment once, and a closed day is mentioned", async () => {
  const { result } = renderHook(() => useBillingAction(() => {}));
  let answer;
  call.mockReturnValue(new Promise((r) => (answer = r)));
  await act(async () => {
    const first = result.current.post("payment", {}, "Saved.");
    expect(await result.current.post("payment", {}, "Saved.")).toBe(false);
    answer({ saved: true, businessDate: addDays(today, 1) });
    await first;
  });
  expect(call).toHaveBeenCalledTimes(1);
  expect(result.current.notice).toMatch(/already closed/);
});

test("late guests can arrive until their stay ends; leaving early needs the invoice", () => {
  call.mockResolvedValue([]);
  const { result } = renderHook(() => useFrontDesk({}), { wrapper: MemoryRouter });
  const { canCheckIn, canCheckOut } = result.current;
  const stay = (bookingStatus, from, to) => ({ bookingStatus, checkIn: addDays(today, from), checkOut: addDays(today, to) });
  expect(canCheckIn(stay("CONFIRMED", 0, 1))).toBe(true);
  expect(canCheckIn(stay("CONFIRMED", -2, 1))).toBe(true);
  expect(canCheckIn(stay("CONFIRMED", -2, 0))).toBe(false);
  expect(canCheckIn(stay("CONFIRMED", 1, 2))).toBe(false);
  expect(canCheckIn(stay("CANCELLED", 0, 1))).toBe(false);
  expect(canCheckOut(stay("CHECKED_IN", -1, 0))).toBe(true);
  expect(canCheckOut(stay("CHECKED_IN", -1, 2))).toBe(false);
  expect(canCheckOut(stay("CHECKED_IN", -1, 2), { status: "ISSUED" })).toBe(true);
});

test("the day closes only when the counted money matches", async () => {
  const day = { from: today, to: today, invoice_total: 500, collections: 400, refunds: 50, net_collections: 350, open_folios: 1 };
  call.mockImplementation(async (path, options) => (options?.method === "POST" ? { saved: true } : [day]));
  render(
    <MemoryRouter initialEntries={["/staff/reports?view=closing"]}>
      <ReportsWorkspace />
    </MemoryRouter>
  );
  const counted = await screen.findByLabelText(/Money you counted/);
  const button = screen.getByRole("button", { name: /Close the day/ });
  fireEvent.change(counted, { target: { value: "300" } });
  expect(screen.getByRole("status").textContent).toMatch(/₹50 less/);
  expect(button.disabled).toBe(true);
  fireEvent.change(counted, { target: { value: "350" } });
  fireEvent.change(screen.getByLabelText("Note"), { target: { value: "All counted" } });
  fireEvent.submit(button.form);
  const confirm = (await screen.findAllByRole("button", { name: /Close the day/, hidden: true })).at(-1);
  fireEvent.click(confirm);
  await waitFor(() => expect(call.mock.calls.some(([path, o]) => path === "/operations/close-day" && o.body.counted === "350" && o.body.notes === "All counted")).toBe(true));
});

test("a new staff account gets a real password, which is then shown once to pass on", async () => {
  call.mockImplementation(async (path, o) => (o?.method === "POST" ? { fullName: o.body.fullName, username: "new.person" } : []));
  render(<StaffDirectory />);
  fireEvent.click(await screen.findByRole("button", { name: /Add staff/ }));
  const form = document.querySelector(".pms-modal form");
  const fill = (name, value) => fireEvent.change(form.elements[name], { target: { value } });
  fill("username", "New.Person");
  fill("fullName", "New Person");
  fill("temporaryPassword", "too short");
  expect(form.checkValidity()).toBe(false);
  fireEvent.click(screen.getByRole("button", { name: /Make one/ }));
  const password = form.elements.temporaryPassword.value;
  expect(form.checkValidity()).toBe(true);
  fireEvent.submit(form);
  await screen.findByText("Give this to New Person");
  expect(call.mock.calls.find(([, o]) => o?.method === "POST")).toEqual([
    "/staff",
    { method: "POST", body: { username: "New.Person", fullName: "New Person", email: null, phone: null, department: null, active: true, temporaryPassword: password } },
  ]);
  screen.getByText(password);
  fireEvent.click(screen.getByRole("button", { name: /passed it on/ }));
  await waitFor(() => expect(screen.queryByText(password)).toBeNull());
});

test("a hotel without rooms says what to do next", async () => {
  call.mockResolvedValue([]);
  render(<RoomsWorkspace initialTab="rooms" />, { wrapper: MemoryRouter });
  await screen.findByText(/Use Add room to add the first one/);
  screen.getByRole("button", { name: /Add room/ });
  cleanup();
  render(<PricesWorkspace />, { wrapper: MemoryRouter });
  await screen.findByText(/Add rooms first/);
});

test("report bars keep every rupee, and exported cells cannot run as formulas", () => {
  const days = Array.from({ length: 45 }, (_, i) => ({ day: addDays("2026-01-01", i), invoice_total: "10.50", collections: 2 }));
  const { groups, unit } = buckets(days);
  expect(unit).toBe("week");
  expect(groups.reduce((n, g) => n + g.invoiced, 0)).toBeCloseTo(472.5);
  expect(groups.at(-1).to).toBe("2026-02-14");
  expect(csv([{ note: "=HYPERLINK(1)" }])).toContain("\"'=HYPERLINK(1)\"");
});
