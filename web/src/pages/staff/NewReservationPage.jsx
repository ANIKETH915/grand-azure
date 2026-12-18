import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Search,
  CheckCircle2,
  ArrowRight,
  ArrowLeft,
  UserPlus,
  Sparkles,
  X,
  LayoutGrid,
  List,
  Pencil,
  Users,
  Layers,
  Check,
  Eye,
} from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { money, label } from "../../services/apiClient.js";
import { hotelToday, nextDay } from "../../utils/stay.js";
import { formatDate } from "../../utils/displayDate.js";
import { types } from "../../components/staff/workspaceConstants.js";
import { Field, Feedback, Status, Table, SnapshotNote, SampleBadge } from "../../components/staff/WorkspaceUI.jsx";
import { useSnapshot } from "../../hooks/useSnapshot.js";
import { useMutation } from "../../hooks/useMutation.js";

export function NewReservation({ embedded = false, onClose, onCreated, onViewReservation }) {
  const { call, account } = useSession();
  const isAdmin = account.role === "ADMIN";
  const nav = useNavigate();
  const m = useMutation();
  const guestSave = useMutation();

  const initialGuestParam = new URLSearchParams(window.location.search).get("guest") || "";
  const [step, setStep] = useState(initialGuestParam ? 2 : 1);
  const [guestId, setGuestId] = useState(initialGuestParam);
  const [guestQuery, setGuestQuery] = useState("");
  const [showNewGuest, setShowNewGuest] = useState(false);

  const [dates, setDates] = useState({
    checkIn: hotelToday(),
    checkOut: nextDay(hotelToday()),
    guestCount: "1",
    preferredType: "ANY",
    preferredFloor: "-1",
    budget: "",
  });

  const [roomView, setRoomView] = useState("cards");
  const [showAllMatching, setShowAllMatching] = useState(false);
  const [available, setAvailable] = useState(null);
  const [allocationMap, setAllocationMap] = useState({});
  const [bestRoomId, setBestRoomId] = useState(null);
  const [pricingHints, setPricingHints] = useState({});
  const [picked, setPicked] = useState(null);
  const [searched, setSearched] = useState(null);
  const [dateError, setDateError] = useState("");
  const [loading, setLoading] = useState(false);
  const [confirmed, setConfirmed] = useState(null);

  const lock = useRef(false);
  const stageHeadingRef = useRef(null);
  const guestSnapshot = useSnapshot("/guests", true);
  const [searchedGuests, setSearchedGuests] = useState(null);
  const [selectedGuestObj, setSelectedGuestObj] = useState(null);
  const allGuests = guestSnapshot.rows || [];

  useEffect(() => {
    const q = guestQuery.trim();
    if (!q) {
      setSearchedGuests(null);
      return;
    }
    const ac = new AbortController();
    const timer = setTimeout(async () => {
      try {
        const res = await call(`/guests?q=${encodeURIComponent(q)}&limit=40&offset=0`, {
          signal: ac.signal,
        });
        if (!ac.signal.aborted) setSearchedGuests(Array.isArray(res) ? res : []);
      } catch {
        if (!ac.signal.aborted) setSearchedGuests(null);
      }
    }, 180);
    return () => {
      clearTimeout(timer);
      ac.abort();
    };
  }, [call, guestQuery]);

  useEffect(() => {
    if (initialGuestParam) {
      setGuestId(initialGuestParam);
      setStep(2);
      setAvailable(null);
      setPicked(null);
      setSearched(null);
      setConfirmed(null);
    }
  }, [initialGuestParam]);

  function goToStep(nextStep) {
    setStep(nextStep);
    setDateError("");
    requestAnimationFrame(() => stageHeadingRef.current?.focus({ preventScroll: true }));
  }

  function resetBooking() {
    setConfirmed(null);
    setPicked(null);
    setAvailable(null);
    setSearched(null);
    setAllocationMap({});
    setBestRoomId(null);
    setDateError("");
    setShowAllMatching(false);
    setStep(1);
  }

  function selectGuest(id, obj = null) {
    setGuestId(String(id));
    if (obj) setSelectedGuestObj(obj);
    setConfirmed(null);
  }

  function updateDates(k, v) {
    setDates((d) => {
      const next = { ...d, [k]: v };
      if (k === "checkIn" && v >= d.checkOut) {
        next.checkOut = nextDay(v);
      }
      return next;
    });
    setAvailable(null);
    setPicked(null);
    setSearched(null);
    setConfirmed(null);
    setDateError("");
  }

  function registerGuest(e) {
    e.preventDefault();
    const form = e.currentTarget;
    const f = new FormData(form);
    guestSave.run(
      "/guests",
      {
        method: "POST",
        body: {
          fullName: f.get("fullName").trim(),
          email: f.get("email").trim(),
          phone: f.get("phone").trim() || null,
          address: f.get("address").trim() || null,
        },
      },
      (created) => {
        form.reset();
        setShowNewGuest(false);
        selectGuest(created.customerId, created);
        guestSnapshot.reload();
        goToStep(2);
      }
    );
  }

  async function checkAvailability(e) {
    e?.preventDefault();
    if (lock.current) return;

    if (!dates.checkIn || !dates.checkOut || dates.checkOut <= dates.checkIn) {
      setDateError("Check-out date must be after the check-in date.");
      return;
    }
    const gCount = Number(dates.guestCount);
    if (!Number.isInteger(gCount) || gCount < 1 || gCount > 20) {
      setDateError("Guest count must be between 1 and 20.");
      return;
    }

    lock.current = true;
    setLoading(true);
    setDateError("");
    setAvailable(null);
    setPicked(null);
    setSearched(null);
    setConfirmed(null);
    setShowAllMatching(false);

    try {
      const floorVal = dates.preferredFloor.trim() === "" ? "-1" : dates.preferredFloor.trim();
      const budgetVal = dates.budget.trim() === "" ? "100000" : dates.budget.trim();

      const availQ = new URLSearchParams({
        checkIn: dates.checkIn,
        checkOut: dates.checkOut,
        guests: String(gCount),
        limit: "100",
        offset: "0",
      });
      const allocQ = new URLSearchParams({
        from: dates.checkIn,
        to: dates.checkOut,
        guests: String(gCount),
        budget: budgetVal,
        floor: /^-?\d+$/.test(floorVal) ? floorVal : "-1",
        type: dates.preferredType || "ANY",
        limit: "50",
        offset: "0",
      });

      const [availData, allocData, priceData] = await Promise.all([
        call("/rooms/available?" + availQ),
        call("/operations/allocation?" + allocQ).catch(() => []),
        isAdmin
          ? call("/operations/pricing?date=" + encodeURIComponent(dates.checkIn) + "&limit=50").catch(() => [])
          : Promise.resolve([]),
      ]);

      const allocRows = Array.isArray(allocData) ? allocData : [];
      const allocByRoom = {};
      allocRows.forEach((rec, index) => {
        allocByRoom[rec.room_id] = { ...rec, rank: index + 1 };
      });

      setAvailable(Array.isArray(availData) ? availData : []);
      setAllocationMap(allocByRoom);
      setBestRoomId(allocRows[0]?.room_id ?? null);
      setPricingHints(
        Object.fromEntries((Array.isArray(priceData) ? priceData : []).map((p) => [p.room_id, p]))
      );
      setSearched({ ...dates });
      goToStep(3);
    } catch (err) {
      setDateError(err.message);
    } finally {
      setLoading(false);
      lock.current = false;
    }
  }

  function confirmBooking() {
    if (!picked || !searched || !guestId || m.busy) return;
    m.run(
      "/bookings",
      {
        method: "POST",
        body: {
          roomId: picked.roomId,
          customerId: Number(guestId),
          checkIn: searched.checkIn,
          checkOut: searched.checkOut,
          guestCount: Number(searched.guestCount),
        },
      },
      (booking) => {
        setConfirmed(booking);
        if (onCreated) onCreated(booking);
      }
    );
  }

  const chosenGuest =
    allGuests.find((g) => String(g.customerId) === String(guestId)) ||
    (searchedGuests || []).find((g) => String(g.customerId) === String(guestId)) ||
    (selectedGuestObj && String(selectedGuestObj.customerId) === String(guestId) ? selectedGuestObj : null);
  const filteredGuests = guestQuery.trim() && searchedGuests !== null ? searchedGuests : allGuests;

  const activeCheckIn = searched?.checkIn || dates.checkIn;
  const activeCheckOut = searched?.checkOut || dates.checkOut;
  const nights =
    activeCheckIn && activeCheckOut && activeCheckOut > activeCheckIn
      ? Math.round((Date.parse(activeCheckOut) - Date.parse(activeCheckIn)) / 86400000)
      : 0;

  // Combine available rooms with allocation ranking & sort best matches first
  const enrichedRooms = (available || [])
    .map((r) => {
      const alloc = allocationMap[r.roomId];
      return {
        ...r,
        score: alloc ? Number(alloc.score) : null,
        rank: alloc ? alloc.rank : 999,
        stayTotal: alloc ? Number(alloc.stay_total) : Number(r.price) * Math.max(1, nights),
        isBest: bestRoomId === r.roomId,
        priceHint: pricingHints[r.roomId] || null,
      };
    })
    .sort((a, b) => a.rank - b.rank || a.price - b.price);

  const hasPrefFilter =
    !showAllMatching &&
    searched &&
    ((searched.preferredType && searched.preferredType !== "ANY") ||
      (searched.preferredFloor && searched.preferredFloor !== "-1" && searched.preferredFloor !== "") ||
      (searched.budget && Number(searched.budget) > 0));

  const displayRooms = hasPrefFilter
    ? enrichedRooms.filter((r) => {
        if (searched.preferredType !== "ANY" && r.roomType !== searched.preferredType) return false;
        if (
          searched.preferredFloor !== "-1" &&
          searched.preferredFloor !== "" &&
          String(r.floor) !== String(searched.preferredFloor).trim()
        ) {
          return false;
        }
        if (searched.budget && Number(searched.budget) > 0 && Number(r.price) > Number(searched.budget)) {
          return false;
        }
        return true;
      })
    : enrichedRooms;

  const canReachStep = (n) => {
    if (confirmed) return n === 4;
    if (n === 1) return true;
    if (n === 2) return Boolean(guestId);
    if (n === 3) return Boolean(guestId && searched);
    if (n === 4) return Boolean(guestId && searched && picked);
    return false;
  };

  const stepMeta = [
    { num: 1, title: "Guest" },
    { num: 2, title: "Stay Details" },
    { num: 3, title: "Room Selection" },
    { num: 4, title: "Review & Confirm" },
  ];

  return (
    <div className="pms-wizard">
      {embedded && (
        <div className="pms-wizard-top">
          <div>
            <h2>New Reservation</h2>
            <p className="pms-note" style={{ margin: "4px 0 0" }}>
              Four-step booking workflow with guest lookup, live availability, and room recommendations.
            </p>
          </div>
          {onClose && (
            <button type="button" className="gx-btn gx-outline" onClick={onClose}>
              <X size={16} aria-hidden="true" /> Return to Front Desk
            </button>
          )}
        </div>
      )}

      <nav aria-label="Reservation progress" className="pms-steps">
        {stepMeta.map((s) => {
          const isCurrent = step === s.num;
          const isDone =
            !isCurrent &&
            ((s.num === 1 && Boolean(guestId)) ||
              (s.num === 2 && Boolean(searched)) ||
              (s.num === 3 && Boolean(picked)) ||
              (s.num === 4 && Boolean(confirmed)));
          const reachable = canReachStep(s.num);
          return (
            <button
              key={s.num}
              type="button"
              disabled={!reachable}
              aria-current={isCurrent ? "step" : undefined}
              className={"pms-step-btn" + (isCurrent ? " active" : isDone ? " done" : "")}
              onClick={() => reachable && goToStep(s.num)}
            >
              <span className="pms-step-num" aria-hidden="true">
                {isDone ? <Check size={14} /> : s.num}
              </span>
              <span>{s.title}</span>
            </button>
          );
        })}
      </nav>

      <div className="pms-booking-layout">
        {/* LEFT 70% STAGE — ACTIVE STEP ONLY */}
        <section className="pms-wizard-stage">
          {/* STEP 1: GUEST */}
          {step === 1 && (
            <>
              <div className="pms-section-head" style={{ marginBottom: 0 }}>
                <div>
                  <h2 ref={stageHeadingRef} tabIndex={-1}>
                    Step 1 · Select or Register Guest
                  </h2>
                  <p>Search by guest name, phone number, email, or reference.</p>
                </div>
                <button
                  type="button"
                  className="gx-btn gx-outline"
                  onClick={() => setShowNewGuest((v) => !v)}
                >
                  <UserPlus size={16} aria-hidden="true" />
                  {showNewGuest ? "Select existing guest" : "Register New Guest"}
                </button>
              </div>

              {showNewGuest ? (
                <form className="pms-form" style={{ margin: 0 }} onSubmit={registerGuest}>
                  <h2>New Guest Profile</h2>
                  <Field title="Full name *">
                    <input name="fullName" required maxLength={120} autoComplete="name" />
                  </Field>
                  <Field title="Email address *">
                    <input name="email" type="email" required maxLength={254} autoComplete="email" />
                  </Field>
                  <Field title="Phone number">
                    <input name="phone" type="tel" maxLength={32} placeholder="+91" autoComplete="tel" />
                  </Field>
                  <Field title="Address (optional)">
                    <input name="address" maxLength={500} autoComplete="street-address" />
                  </Field>
                  <div className="gx-actions">
                    <button className="gx-btn gx-gold" disabled={guestSave.busy}>
                      {guestSave.busy ? "Saving…" : "Save & Continue"}
                    </button>
                    <button
                      type="button"
                      className="gx-btn gx-outline"
                      onClick={() => setShowNewGuest(false)}
                    >
                      Cancel
                    </button>
                  </div>
                </form>
              ) : (
                <>
                  <Field title="Search guest directory">
                    <input
                      type="search"
                      value={guestQuery}
                      onChange={(e) => setGuestQuery(e.target.value)}
                      placeholder="Type guest name, phone, email, or #ID…"
                    />
                  </Field>

                  {chosenGuest && (
                    <div className="pms-selected-box">
                      <div>
                        <strong style={{ display: "block", fontSize: "1rem" }}>
                          {chosenGuest.fullName} (#{chosenGuest.customerId})
                        </strong>
                        <span style={{ fontSize: "0.875rem", color: "var(--muted)" }}>
                          {chosenGuest.email}
                          {chosenGuest.phone ? ` · ${chosenGuest.phone}` : ""}
                          {chosenGuest.address ? ` · ${chosenGuest.address}` : ""}
                        </span>
                      </div>
                      <button
                        type="button"
                        className="gx-btn gx-gold"
                        onClick={() => goToStep(2)}
                      >
                        Continue to Stay Details <ArrowRight size={16} aria-hidden="true" />
                      </button>
                    </div>
                  )}

                  <SnapshotNote data={guestSnapshot} />

                  {guestSnapshot.rows && (
                    <div className="pms-guest-list" role="listbox" aria-label="Guest directory">
                      {filteredGuests.length === 0 ? (
                        <p className="pms-note">
                          No matching guests found. Try a different term or register a new guest.
                        </p>
                      ) : (
                        filteredGuests.map((g) => {
                          const isSelected = String(g.customerId) === String(guestId);
                          return (
                            <button
                              key={g.customerId}
                              type="button"
                              role="option"
                              aria-selected={isSelected}
                              className={"pms-guest-option" + (isSelected ? " selected" : "")}
                              onClick={() => selectGuest(g.customerId, g)}
                            >
                              <strong>{g.fullName}</strong>
                              <span>{g.email}</span>
                              <span>{g.phone || "No phone on file"}</span>
                              <SampleBadge kind="guests" id={g.customerId} />
                            </button>
                          );
                        })
                      )}
                    </div>
                  )}
                </>
              )}

              <Feedback m={guestSave} />

              <div className="pms-wizard-footer">
                <span className="pms-note" style={{ margin: 0 }}>
                  {chosenGuest
                    ? `Selected: ${chosenGuest.fullName}`
                    : "Choose a guest or register a new profile to proceed."}
                </span>
                <button
                  type="button"
                  className="gx-btn gx-gold"
                  disabled={!guestId}
                  onClick={() => goToStep(2)}
                >
                  Next: Stay Details <ArrowRight size={16} aria-hidden="true" />
                </button>
              </div>
            </>
          )}

          {/* STEP 2: STAY DETAILS */}
          {step === 2 && (
            <form onSubmit={checkAvailability} style={{ display: "grid", gap: "20px" }}>
              <div className="pms-section-head" style={{ marginBottom: 0 }}>
                <div>
                  <h2 ref={stageHeadingRef} tabIndex={-1}>
                    Step 2 · Stay Details &amp; Preferences
                  </h2>
                  <p>
                    Enter stay dates, guest count, and optional room preferences to check live room availability.
                  </p>
                </div>
              </div>

              <div className="pms-wizard-grid">
                <Field title="Check-in date *">
                  <input
                    type="date"
                    min={hotelToday()}
                    value={dates.checkIn}
                    onChange={(e) => updateDates("checkIn", e.target.value)}
                    required
                    disabled={loading}
                  />
                </Field>
                <Field title="Check-out date *">
                  <input
                    type="date"
                    min={nextDay(dates.checkIn)}
                    value={dates.checkOut}
                    onChange={(e) => updateDates("checkOut", e.target.value)}
                    required
                    disabled={loading}
                  />
                </Field>
                <Field title="Guests *">
                  <input
                    type="number"
                    min="1"
                    max="20"
                    value={dates.guestCount}
                    onChange={(e) => updateDates("guestCount", e.target.value)}
                    required
                    disabled={loading}
                  />
                </Field>
                <Field title="Preferred room category">
                  <select
                    value={dates.preferredType}
                    onChange={(e) => updateDates("preferredType", e.target.value)}
                    disabled={loading}
                  >
                    <option value="ANY">Any category</option>
                    {types.map((t) => (
                      <option key={t} value={t}>
                        {label(t)}
                      </option>
                    ))}
                  </select>
                </Field>
                <Field title="Preferred floor (optional)">
                  <input
                    type="number"
                    min="-1"
                    max="200"
                    value={dates.preferredFloor === "-1" ? "" : dates.preferredFloor}
                    onChange={(e) => updateDates("preferredFloor", e.target.value)}
                    placeholder="Any floor"
                    disabled={loading}
                  />
                </Field>
                <Field title="Target nightly budget in INR (optional)">
                  <input
                    type="number"
                    min="500"
                    step="500"
                    value={dates.budget}
                    onChange={(e) => updateDates("budget", e.target.value)}
                    placeholder="No limit"
                    disabled={loading}
                  />
                </Field>
              </div>

              {nights > 0 && (
                <p className="pms-note" style={{ margin: 0 }}>
                  Stay duration: <strong>{nights} {nights === 1 ? "night" : "nights"}</strong> (
                  {formatDate(dates.checkIn)} – {formatDate(dates.checkOut)}).
                </p>
              )}

              {dateError && (
                <div className="pms-banner error" role="alert" style={{ margin: 0 }}>
                  <span>{dateError}</span>
                </div>
              )}

              <div className="pms-wizard-footer">
                <button
                  type="button"
                  className="gx-btn gx-outline"
                  disabled={loading}
                  onClick={() => goToStep(1)}
                >
                  <ArrowLeft size={16} aria-hidden="true" /> Back to Guest
                </button>
                <button type="submit" className="gx-btn gx-gold" disabled={loading}>
                  <Search size={16} aria-hidden="true" />
                  {loading ? "Checking Availability…" : "Check Availability"}
                </button>
              </div>
            </form>
          )}

          {/* STEP 3: ROOM SELECTION */}
          {step === 3 && (
            <>
              <div className="pms-section-head" style={{ marginBottom: 0 }}>
                <div>
                  <h2 ref={stageHeadingRef} tabIndex={-1}>
                    Step 3 · Room Selection
                  </h2>
                  <p>
                    {displayRooms.length} available room{displayRooms.length === 1 ? "" : "s"} for{" "}
                    {formatDate(searched.checkIn)} – {formatDate(searched.checkOut)} ({nights}{" "}
                    {nights === 1 ? "night" : "nights"}).
                  </p>
                </div>
                <div className="pms-tabs" role="group" aria-label="Room display layout">
                  <button
                    type="button"
                    className={"pms-tab" + (roomView === "cards" ? " active" : "")}
                    onClick={() => setRoomView("cards")}
                  >
                    <LayoutGrid size={14} aria-hidden="true" /> Cards
                  </button>
                  <button
                    type="button"
                    className={"pms-tab" + (roomView === "list" ? " active" : "")}
                    onClick={() => setRoomView("list")}
                  >
                    <List size={14} aria-hidden="true" /> Compact list
                  </button>
                </div>
              </div>

              {hasPrefFilter && (
                <div className="pms-banner success" style={{ margin: 0, justifyContent: "space-between" }}>
                  <span>
                    Filtered by preferences ({label(searched.preferredType)}
                    {searched.preferredFloor && searched.preferredFloor !== "-1"
                      ? `, Floor ${searched.preferredFloor}`
                      : ""}
                    {searched.budget ? `, up to ${money(Number(searched.budget))}/night` : ""}).
                  </span>
                  <button
                    type="button"
                    className="gx-link"
                    onClick={() => setShowAllMatching(true)}
                  >
                    Show all {enrichedRooms.length} available rooms
                  </button>
                </div>
              )}

              {displayRooms.length === 0 ? (
                <div className="pms-empty">
                  <span>
                    {enrichedRooms.length > 0
                      ? "No available rooms match all selected preferences."
                      : "No rooms are available for these stay dates and guest count."}
                  </span>
                  {enrichedRooms.length > 0 ? (
                    <button
                      type="button"
                      className="gx-btn gx-outline"
                      onClick={() => setShowAllMatching(true)}
                    >
                      Show all {enrichedRooms.length} available rooms
                    </button>
                  ) : (
                    <button
                      type="button"
                      className="gx-btn gx-outline"
                      onClick={() => goToStep(2)}
                    >
                      Adjust stay dates
                    </button>
                  )}
                </div>
              ) : roomView === "cards" ? (
                <div className="pms-select-room-grid">
                  {displayRooms.map((r) => {
                    const isSelected = picked?.roomId === r.roomId;
                    return (
                      <button
                        type="button"
                        key={r.roomId}
                        aria-pressed={isSelected}
                        className={
                          "pms-select-room-card" +
                          (r.isBest ? " best" : "") +
                          (isSelected ? " selected" : "")
                        }
                        onClick={() => setPicked(r)}
                      >
                        <div className="ga-smart-top">
                          <strong style={{ fontSize: "1.1rem" }}>Room {r.roomNumber}</strong>
                          {r.isBest ? (
                            <span className="pms-best-tag">
                              <Sparkles size={12} aria-hidden="true" /> Best Match
                            </span>
                          ) : (
                            <Status value={r.status} />
                          )}
                        </div>
                        <div className="pms-room-meta">
                          <span>{label(r.roomType)}</span>
                          <span>
                            <Layers size={13} aria-hidden="true" /> Floor {r.floor}
                          </span>
                          <span>
                            <Users size={13} aria-hidden="true" /> Up to {r.capacity}
                          </span>
                        </div>
                        <SampleBadge kind="rooms" id={r.roomId} />
                        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "baseline", gap: "8px", paddingTop: "8px", borderTop: "1px solid var(--pms-border)" }}>
                          <div>
                            <div style={{ fontSize: "1rem", fontWeight: 700 }}>{money(r.price)}</div>
                            <small style={{ color: "var(--muted)" }}>per night</small>
                          </div>
                          <div style={{ textAlign: "right" }}>
                            <div style={{ fontSize: "1rem", fontWeight: 700 }}>{money(r.stayTotal)}</div>
                            <small style={{ color: "var(--muted)" }}>est. {nights} {nights === 1 ? "night" : "nights"}</small>
                          </div>
                        </div>
                        {r.score != null && (
                          <small style={{ color: "var(--muted)" }}>
                            Allocation rank #{r.rank} · Match score {r.score}
                            {r.priceHint && Number(r.priceHint.adjustment_pct) !== 0
                              ? ` · Demand ${r.priceHint.adjustment_pct > 0 ? "+" : ""}${r.priceHint.adjustment_pct}%`
                              : ""}
                          </small>
                        )}
                      </button>
                    );
                  })}
                </div>
              ) : (
                <Table
                  headers={["Room", "Category", "Floor", "Capacity", "Nightly Rate", "Est. Stay Total", "Select"]}
                  rows={displayRooms}
                  render={(r) => {
                    const isSelected = picked?.roomId === r.roomId;
                    return (
                      <tr key={r.roomId} className={isSelected ? "ga-selected" : ""}>
                        <td>
                          <strong>Room {r.roomNumber}</strong>
                          <div><SampleBadge kind="rooms" id={r.roomId} /></div>
                          {r.isBest && (
                            <div style={{ marginTop: "3px" }}>
                              <span className="pms-best-tag">Best Match</span>
                            </div>
                          )}
                        </td>
                        <td>{label(r.roomType)}</td>
                        <td>Floor {r.floor}</td>
                        <td>Up to {r.capacity}</td>
                        <td>{money(r.price)}</td>
                        <td>
                          <strong>{money(r.stayTotal)}</strong>
                        </td>
                        <td>
                          <button
                            type="button"
                            className={"gx-btn " + (isSelected ? "gx-gold" : "gx-outline")}
                            onClick={() => setPicked(r)}
                          >
                            {isSelected ? "Selected" : "Select"}
                          </button>
                        </td>
                      </tr>
                    );
                  }}
                />
              )}

              <div className="pms-wizard-footer">
                <button type="button" className="gx-btn gx-outline" onClick={() => goToStep(2)}>
                  <ArrowLeft size={16} aria-hidden="true" /> Edit Stay Details
                </button>
                <button
                  type="button"
                  className="gx-btn gx-gold"
                  disabled={!picked}
                  onClick={() => goToStep(4)}
                >
                  Review &amp; Confirm <ArrowRight size={16} aria-hidden="true" />
                </button>
              </div>
            </>
          )}

          {/* STEP 4: REVIEW & CONFIRM */}
          {step === 4 && (
            <>
              <div className="pms-section-head" style={{ marginBottom: 0 }}>
                <div>
                  <h2 ref={stageHeadingRef} tabIndex={-1}>
                    {confirmed ? `Reservation #${confirmed.bookingId} Confirmed` : "Step 4 · Review & Confirm"}
                  </h2>
                  <p>
                    {confirmed
                      ? "Your reservation has been saved and confirmed by the hotel server."
                      : "Verify guest information, stay dates, selected room, and estimated room charges before confirming."}
                  </p>
                </div>
              </div>

              {confirmed ? (
                <div style={{ display: "grid", gap: "18px" }}>
                  <div className="pms-banner success" role="status" style={{ margin: 0 }}>
                    <CheckCircle2 size={20} aria-hidden="true" />
                    <div>
                      <strong>Booking #{confirmed.bookingId} is confirmed</strong> · Server-confirmed total:{" "}
                      <strong>{money(confirmed.totalAmount)}</strong> ({label(confirmed.bookingStatus)})
                    </div>
                  </div>

                  <div className="pms-review-grid">
                    <div className="pms-review-section">
                      <div>
                        <strong>Guest</strong>
                        <p className="pms-note" style={{ margin: "4px 0 0" }}>
                          {chosenGuest?.fullName || `Guest #${confirmed.customerId}`}
                          {chosenGuest?.email ? ` · ${chosenGuest.email}` : ""}
                        </p>
                      </div>
                      <div>
                        <strong>Stay &amp; Room</strong>
                        <p className="pms-note" style={{ margin: "4px 0 0" }}>
                          Room {picked?.roomNumber || confirmed.roomId} · {formatDate(confirmed.checkIn)} –{" "}
                          {formatDate(confirmed.checkOut)} ({confirmed.guestCount} guests)
                        </p>
                      </div>
                    </div>
                  </div>

                  <div className="pms-wizard-footer">
                    <div className="ga-actions">
                      <button
                        type="button"
                        className="gx-btn gx-gold"
                        onClick={() => {
                          if (onViewReservation) {
                            onViewReservation(confirmed);
                          } else {
                            nav("/staff/front-desk?booking=" + confirmed.bookingId);
                          }
                        }}
                      >
                        <Eye size={16} aria-hidden="true" /> View Reservation
                      </button>
                      <button
                        type="button"
                        className="gx-btn gx-outline"
                        onClick={() => {
                          if (onClose) onClose();
                          else nav("/staff/front-desk");
                        }}
                      >
                        Return to Front Desk
                      </button>
                    </div>
                    <button type="button" className="gx-link" onClick={resetBooking}>
                      Start another booking
                    </button>
                  </div>
                </div>
              ) : (
                <>
                  <div className="pms-review-grid">
                    <div className="pms-review-section">
                      <div>
                        <small style={{ color: "var(--muted)", fontWeight: 600 }}>GUEST</small>
                        <div style={{ fontWeight: 700, fontSize: "1rem", marginTop: "3px" }}>
                          {chosenGuest?.fullName || `Guest #${guestId}`}
                        </div>
                        {chosenGuest && (
                          <div style={{ fontSize: "0.875rem", color: "var(--muted)", marginTop: "2px" }}>
                            {chosenGuest.email}
                            {chosenGuest.phone ? ` · ${chosenGuest.phone}` : ""}
                          </div>
                        )}
                      </div>
                      <button type="button" className="gx-btn gx-outline" onClick={() => goToStep(1)}>
                        <Pencil size={14} aria-hidden="true" /> Edit
                      </button>
                    </div>

                    <div className="pms-review-section">
                      <div>
                        <small style={{ color: "var(--muted)", fontWeight: 600 }}>STAY DETAILS</small>
                        <div style={{ fontWeight: 700, fontSize: "1rem", marginTop: "3px" }}>
                          {formatDate(searched?.checkIn || dates.checkIn)} –{" "}
                          {formatDate(searched?.checkOut || dates.checkOut)} ({nights}{" "}
                          {nights === 1 ? "night" : "nights"})
                        </div>
                        <div style={{ fontSize: "0.875rem", color: "var(--muted)", marginTop: "2px" }}>
                          {searched?.guestCount || dates.guestCount} guest(s)
                        </div>
                      </div>
                      <button type="button" className="gx-btn gx-outline" onClick={() => goToStep(2)}>
                        <Pencil size={14} aria-hidden="true" /> Edit
                      </button>
                    </div>

                    <div className="pms-review-section">
                      <div>
                        <small style={{ color: "var(--muted)", fontWeight: 600 }}>SELECTED ROOM &amp; ESTIMATE</small>
                        <div style={{ fontWeight: 700, fontSize: "1rem", marginTop: "3px" }}>
                          Room {picked?.roomNumber} · {label(picked?.roomType)} (Floor {picked?.floor})
                        </div>
                        <div style={{ fontSize: "0.875rem", color: "var(--muted)", marginTop: "2px" }}>
                          {money(picked?.price)} × {nights} {nights === 1 ? "night" : "nights"} ={" "}
                          <strong>
                            {money(
                              picked?.stayTotal ??
                                (Math.round(Number(picked?.price || 0) * 100) * Math.max(1, nights)) / 100
                            )}
                          </strong>{" "}
                          (Estimated before taxes/services)
                        </div>
                      </div>
                      <button type="button" className="gx-btn gx-outline" onClick={() => goToStep(3)}>
                        <Pencil size={14} aria-hidden="true" /> Edit
                      </button>
                    </div>
                  </div>

                  <Feedback m={m} />

                  <div className="pms-wizard-footer">
                    <button
                      type="button"
                      className="gx-btn gx-outline"
                      disabled={m.busy}
                      onClick={() => goToStep(3)}
                    >
                      <ArrowLeft size={16} aria-hidden="true" /> Back to Rooms
                    </button>
                    <button
                      type="button"
                      className="gx-btn gx-gold"
                      disabled={!guestId || !picked || !searched || m.busy}
                      onClick={confirmBooking}
                    >
                      {m.busy ? "Confirming…" : "Confirm Reservation"}
                      <ArrowRight size={16} aria-hidden="true" />
                    </button>
                  </div>
                </>
              )}
            </>
          )}
        </section>

        {/* RIGHT 30% SUMMARY PANEL */}
        <aside className="pms-panel pms-booking-summary" aria-label="Reservation Summary">
          <h2>Reservation Summary</h2>
          <dl className="pms-dl">
            <dt>Guest</dt>
            <dd>{chosenGuest?.fullName || (guestId ? `Guest #${guestId}` : "Not selected")}</dd>
            <dt>Check-in</dt>
            <dd>{formatDate(activeCheckIn)}</dd>
            <dt>Check-out</dt>
            <dd>{formatDate(activeCheckOut)}</dd>
            <dt>Nights</dt>
            <dd>{nights || "—"}</dd>
            <dt>Guests</dt>
            <dd>{searched?.guestCount || dates.guestCount}</dd>
            <dt>Room</dt>
            <dd>{picked ? `Room ${picked.roomNumber} (${label(picked.roomType)})` : "Not selected"}</dd>
            <dt>Nightly rate</dt>
            <dd>{picked ? money(picked.price) : "—"}</dd>
          </dl>

          <div className="pms-total">
            <span>{confirmed ? "Confirmed room total" : "Estimated room charges"}</span>
            <strong>
              {confirmed
                ? money(confirmed.totalAmount)
                : picked && nights
                  ? money(
                      picked.stayTotal ??
                        (Math.round(Number(picked.price || 0) * 100) * Math.max(1, nights)) / 100
                    )
                  : "—"}
            </strong>
          </div>

          <p className="pms-note" style={{ margin: 0 }}>
            {confirmed
              ? `Status: ${label(confirmed.bookingStatus)}. Taxes and additional services are managed in Guest Folio & Checkout.`
              : "Estimated charges reflect nightly room rate only. Final total is confirmed by the hotel server."}
          </p>
        </aside>
      </div>
    </div>
  );
}
