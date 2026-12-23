import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { ArrowLeft, CheckCircle2, UserPlus, LayoutGrid, List, Check } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { money, label } from "../../services/apiClient.js";
import { hotelToday, nextDay } from "../../utils/stay.js";
import { formatDate, formatStay } from "../../utils/displayDate.js";
import { types } from "../../components/staff/workspaceConstants.js";
import { Field, Feedback, Table, SnapshotNote, SampleBadge } from "../../components/staff/WorkspaceUI.jsx";
import { useSnapshot } from "../../hooks/useSnapshot.js";
import { useMutation } from "../../hooks/useMutation.js";

export function NewReservation({ onClose, onCreated, onViewReservation }) {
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
    { num: 2, title: "Dates" },
    { num: 3, title: "Room" },
    { num: 4, title: "Confirm" },
  ];

  return (
    <div className="pms-wizard">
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
                {isDone ? <Check size={16} /> : s.num}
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
              <div className="pms-section-head">
                <h2 ref={stageHeadingRef} tabIndex={-1}>
                  {showNewGuest ? "New guest" : "Who is staying?"}
                </h2>
                <button
                  type="button"
                  className="gx-btn gx-outline"
                  onClick={() => {
                    guestSave.clear();
                    setShowNewGuest((v) => !v);
                  }}
                >
                  {showNewGuest ? (
                    "Choose an existing guest"
                  ) : (
                    <>
                      <UserPlus size={18} aria-hidden="true" /> New guest
                    </>
                  )}
                </button>
              </div>

              {showNewGuest ? (
                <form className="pms-wizard-grid" onSubmit={registerGuest}>
                  <Field title="Full name">
                    <input name="fullName" required maxLength={120} autoComplete="name" />
                  </Field>
                  <Field title="Email">
                    <input name="email" type="email" required maxLength={254} autoComplete="email" />
                  </Field>
                  <Field title="Phone (optional)">
                    <input name="phone" type="tel" maxLength={32} placeholder="+91" autoComplete="tel" />
                  </Field>
                  <Field title="Address (optional)">
                    <input name="address" maxLength={500} autoComplete="street-address" />
                  </Field>
                  <div className="ga-actions">
                    <button className="gx-btn gx-gold" disabled={guestSave.busy}>
                      {guestSave.busy ? "Saving…" : "Save and choose dates"}
                    </button>
                  </div>
                </form>
              ) : (
                <>
                  <Field title="Find a guest">
                    <input
                      type="search"
                      value={guestQuery}
                      onChange={(e) => setGuestQuery(e.target.value)}
                      placeholder="Name, phone or email"
                    />
                  </Field>

                  <SnapshotNote data={guestSnapshot} />

                  {guestSnapshot.rows && (
                    <div className="pms-guest-list" role="listbox" aria-label="Guest directory">
                      {filteredGuests.length === 0 ? (
                        <p className="pms-note">
                          No guest matches that. Check the spelling, or add a new guest.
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
                              <span>{g.phone || g.email}</span>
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

              {!showNewGuest && (
                <div className="pms-wizard-footer">
                  <span>{chosenGuest && <strong>{chosenGuest.fullName}</strong>}</span>
                  <button type="button" className="gx-btn gx-gold" disabled={!guestId} onClick={() => goToStep(2)}>
                    Choose dates
                  </button>
                </div>
              )}
            </>
          )}

          {/* STEP 2: STAY DETAILS */}
          {step === 2 && (
            <form className="pms-wizard" onSubmit={checkAvailability}>
              <h2 ref={stageHeadingRef} tabIndex={-1}>
                When are they staying?
              </h2>

              <div className="pms-wizard-grid">
                <Field title="Arrives">
                  <input
                    type="date"
                    min={hotelToday()}
                    value={dates.checkIn}
                    onChange={(e) => updateDates("checkIn", e.target.value)}
                    required
                    disabled={loading}
                  />
                </Field>
                <Field title="Leaves">
                  <input
                    type="date"
                    min={nextDay(dates.checkIn)}
                    value={dates.checkOut}
                    onChange={(e) => updateDates("checkOut", e.target.value)}
                    required
                    disabled={loading}
                  />
                </Field>
                <Field title="How many guests?">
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
              </div>
              {nights > 0 && (
                <p>
                  <strong>
                    {nights} {nights === 1 ? "night" : "nights"}
                  </strong>
                  , {formatStay(dates.checkIn, dates.checkOut)}
                </p>
              )}
              <h3>Anything they prefer? (optional)</h3>
              <div className="pms-wizard-grid">
                <Field title="Room type">
                  <select
                    value={dates.preferredType}
                    onChange={(e) => updateDates("preferredType", e.target.value)}
                    disabled={loading}
                  >
                    <option value="ANY">Any type</option>
                    {types.map((t) => (
                      <option key={t} value={t}>
                        {label(t)}
                      </option>
                    ))}
                  </select>
                </Field>
                <Field title="Floor">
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
                <Field title="Most they'll pay per night (₹)">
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

              {dateError && (
                <div className="pms-banner error" role="alert">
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
                  <ArrowLeft size={18} aria-hidden="true" /> Guest
                </button>
                <button type="submit" className="gx-btn gx-gold" disabled={loading}>
                  {loading ? "Looking for rooms…" : "Show free rooms"}
                </button>
              </div>
            </form>
          )}

          {/* STEP 3: ROOM SELECTION */}
          {step === 3 && (
            <>
              <div className="pms-section-head">
                <div>
                  <h2 ref={stageHeadingRef} tabIndex={-1}>
                    Which room?
                  </h2>
                  <p>
                    {displayRooms.length} free, {formatStay(searched.checkIn, searched.checkOut)}
                  </p>
                </div>
                <div className="pms-tabs" role="group" aria-label="Room display layout">
                  <button
                    type="button"
                    className={"pms-tab" + (roomView === "cards" ? " active" : "")}
                    onClick={() => setRoomView("cards")}
                  >
                    <LayoutGrid size={16} aria-hidden="true" /> Cards
                  </button>
                  <button
                    type="button"
                    className={"pms-tab" + (roomView === "list" ? " active" : "")}
                    onClick={() => setRoomView("list")}
                  >
                    <List size={16} aria-hidden="true" /> List
                  </button>
                </div>
              </div>

              {hasPrefFilter && (
                <div className="pms-banner info">
                  <span>
                    Showing only rooms they would like:{" "}
                    {[
                      searched.preferredType !== "ANY" && label(searched.preferredType).toLowerCase(),
                      searched.preferredFloor && searched.preferredFloor !== "-1" && `floor ${searched.preferredFloor}`,
                      searched.budget && `up to ${money(Number(searched.budget))}`,
                    ]
                      .filter(Boolean)
                      .join(", ")}
                    .
                  </span>
                  <button
                    type="button"
                    className="gx-link"
                    onClick={() => setShowAllMatching(true)}
                  >
                    Show all {enrichedRooms.length}
                  </button>
                </div>
              )}

              {displayRooms.length === 0 ? (
                <div className="pms-empty">
                  <span>
                    {enrichedRooms.length > 0
                      ? "Rooms are free, but none match what they prefer."
                      : "No room is free for these dates and this many guests."}
                  </span>
                  {enrichedRooms.length > 0 ? (
                    <button
                      type="button"
                      className="gx-btn gx-outline"
                      onClick={() => setShowAllMatching(true)}
                    >
                      Show all {enrichedRooms.length} free rooms
                    </button>
                  ) : (
                    <button
                      type="button"
                      className="gx-btn gx-outline"
                      onClick={() => goToStep(2)}
                    >
                      Change dates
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
                        <span className="pms-room-card-top">
                          <strong className="pms-room-number">{r.roomNumber}</strong>
                          {r.isBest && <span className="pms-pill info">Best fit</span>}
                        </span>
                        <span>
                          {label(r.roomType)}, floor {r.floor}, sleeps {r.capacity}
                        </span>
                        {r.status !== "AVAILABLE" && (
                          <small className="is-warn">
                            {{ CLEANING: "Being cleaned now", OCCUPIED: "Occupied until then" }[r.status] || label(r.status)}
                          </small>
                        )}
                        <span>
                          <strong>{money(r.stayTotal)}</strong> for {nights} {nights === 1 ? "night" : "nights"}
                          <small>
                            {money(r.price)} a night
                            {r.priceHint && Number(r.priceHint.adjustment_pct) !== 0
                              ? `, suggested ${money(Number(r.priceHint.recommended))}`
                              : ""}
                          </small>
                        </span>
                        <SampleBadge kind="rooms" id={r.roomId} />
                      </button>
                    );
                  })}
                </div>
              ) : (
                <Table
                  headers={["Room", "Type", "Floor", "Sleeps", "Per night", "Whole stay", ""]}
                  rows={displayRooms}
                  render={(r) => {
                    const isSelected = picked?.roomId === r.roomId;
                    return (
                      <tr key={r.roomId} className={isSelected ? "ga-selected" : ""}>
                        <td>
                          <strong>{r.roomNumber}</strong> <SampleBadge kind="rooms" id={r.roomId} />{" "}
                          {r.isBest && <span className="pms-pill info">Best fit</span>}
                        </td>
                        <td>{label(r.roomType)}</td>
                        <td>{r.floor}</td>
                        <td>{r.capacity}</td>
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
                            {isSelected ? "Chosen" : "Choose"}
                          </button>
                        </td>
                      </tr>
                    );
                  }}
                />
              )}

              <div className="pms-wizard-footer">
                <button type="button" className="gx-btn gx-outline" onClick={() => goToStep(2)}>
                  <ArrowLeft size={18} aria-hidden="true" /> Dates
                </button>
                <button
                  type="button"
                  className="gx-btn gx-gold"
                  disabled={!picked}
                  onClick={() => goToStep(4)}
                >
                  Check the booking
                </button>
              </div>
            </>
          )}

          {/* STEP 4: REVIEW & CONFIRM */}
          {step === 4 && (
            <>
              <h2 ref={stageHeadingRef} tabIndex={-1}>
                {confirmed ? "Booking saved" : "Is everything right?"}
              </h2>

              {confirmed ? (
                <>
                  <div className="pms-banner success" role="status">
                    <CheckCircle2 size={20} aria-hidden="true" />
                    <span>
                      {chosenGuest?.fullName || "The guest"} has room {picked?.roomNumber || confirmed.roomId},{" "}
                      {formatStay(confirmed.checkIn, confirmed.checkOut)}. Booking number <strong>#{confirmed.bookingId}</strong>
                      , room total <strong>{money(confirmed.totalAmount)}</strong>.
                    </span>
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
                        See the booking
                      </button>
                      <button
                        type="button"
                        className="gx-btn gx-outline"
                        onClick={() => {
                          if (onClose) onClose();
                          else nav("/staff/front-desk");
                        }}
                      >
                        Front desk
                      </button>
                    </div>
                    <button type="button" className="gx-link" onClick={resetBooking}>
                      Make another booking
                    </button>
                  </div>
                </>
              ) : (
                <>
                  <ul className="pms-list">
                    {[
                      [
                        1,
                        "Guest",
                        chosenGuest?.fullName || `Guest #${guestId}`,
                        [chosenGuest?.phone, chosenGuest?.email].filter(Boolean).join(", "),
                      ],
                      [
                        2,
                        "Dates",
                        formatStay(activeCheckIn, activeCheckOut),
                        `${nights} ${nights === 1 ? "night" : "nights"}, ${searched?.guestCount || dates.guestCount} ${
                          Number(searched?.guestCount || dates.guestCount) === 1 ? "guest" : "guests"
                        }`,
                      ],
                      [
                        3,
                        "Room",
                        `Room ${picked?.roomNumber}, ${label(picked?.roomType).toLowerCase()}`,
                        `Floor ${picked?.floor}, ${money(picked?.price)} a night`,
                      ],
                    ].map(([target, name, main, more]) => (
                      <li key={name}>
                        <span className="pms-list-label">{name}</span>
                        <div>
                          <strong>{main}</strong>
                          <small>{more}</small>
                        </div>
                        <button type="button" className="gx-link" onClick={() => goToStep(target)}>
                          Change
                        </button>
                      </li>
                    ))}
                  </ul>

                  <Feedback m={m} />

                  <div className="pms-wizard-footer">
                    <button
                      type="button"
                      className="gx-btn gx-outline"
                      disabled={m.busy}
                      onClick={() => goToStep(3)}
                    >
                      <ArrowLeft size={18} aria-hidden="true" /> Room
                    </button>
                    <button
                      type="button"
                      className="gx-btn gx-gold"
                      disabled={!guestId || !picked || !searched || m.busy}
                      onClick={confirmBooking}
                    >
                      {m.busy ? "Saving…" : "Book this room"}
                    </button>
                  </div>
                </>
              )}
            </>
          )}
        </section>

        {/* RIGHT 30% SUMMARY PANEL */}
        <aside className="pms-panel pms-booking-summary" aria-label="This booking">
          <h2>This booking</h2>
          <dl className="pms-dl">
            <dt>Guest</dt>
            <dd>{chosenGuest?.fullName || (guestId ? `Guest #${guestId}` : "Not chosen")}</dd>
            <dt>Arrives</dt>
            <dd>{formatDate(activeCheckIn)}</dd>
            <dt>Leaves</dt>
            <dd>{formatDate(activeCheckOut)}</dd>
            <dt>Nights</dt>
            <dd>{nights || "—"}</dd>
            <dt>Guests</dt>
            <dd>{searched?.guestCount || dates.guestCount}</dd>
            <dt>Room</dt>
            <dd>{picked ? `${picked.roomNumber}, ${label(picked.roomType).toLowerCase()}` : "Not chosen"}</dd>
            <dt>Per night</dt>
            <dd>{picked ? money(picked.price) : "—"}</dd>
          </dl>

          <div className="pms-total">
            <span>Room total</span>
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

          <p className="pms-note">Before tax and extras. Those go on the bill.</p>
        </aside>
      </div>
    </div>
  );
}
