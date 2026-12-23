import { useEffect, useRef, useState } from "react";
import { Link, NavLink, Navigate, Route, Routes, useNavigate, useLocation } from "react-router-dom";
import {
  AlertTriangle,
  BarChart3,
  BedDouble,
  CalendarDays,
  Building,
  ConciergeBell,
  History,
  Info,
  Menu,
  Receipt,
  Tags,
  UserCog,
  UsersRound,
  X,
} from "lucide-react";
import { StaffDirectory } from "../components/admin/StaffDirectory.jsx";
import { ActivityLog } from "../components/admin/ActivityLog.jsx";
import { ChangePassword } from "../pages/staff/ChangePasswordPage.jsx";
import { useSession } from "../context/SessionContext.jsx";
import { reception, inventory, allowed } from "../components/staff/workspaceConstants.js";
import { TodayPage } from "../pages/staff/TodayPage.jsx";
import { WorkspaceSidebar } from "../components/workspace/WorkspaceSidebar.jsx";
import { WorkspaceHeader } from "../components/workspace/WorkspaceHeader.jsx";
import { FrontDesk } from "../pages/staff/FrontDeskPage.jsx";
import { GuestWorkspace } from "../components/guests/GuestWorkspace.jsx";
import { RoomsWorkspace } from "../components/rooms/RoomsWorkspace.jsx";
import { BillingDesk } from "../components/billing/BillingDesk.jsx";
import { ReportsWorkspace } from "../components/admin/ReportsWorkspace.jsx";
import { PricesWorkspace } from "../components/admin/PricesWorkspace.jsx";
import { HotelDetails } from "../components/admin/HotelDetails.jsx";
import "../styles/staff.css";
import "../styles/workspace.css";
import "../styles/frontdesk.css";
import "../styles/guests.css";
import "../styles/rooms.css";
import "../styles/billing.css";
import "../styles/admin.css";

function initials(name) {
  const parts = String(name || "GA").trim().split(/\s+/);
  return (parts[0]?.[0] || "G") + (parts[1]?.[0] || parts[0]?.[1] || "");
}

function formatRemaining(seconds) {
  const s = Math.max(0, Math.floor(seconds));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = s % 60;
  return [h, String(m).padStart(2, "0"), String(sec).padStart(2, "0")].join(":");
}

const NAV_KEY = "ga-workspace-nav";

/** The saved choice if there is one; otherwise the menu starts as icons on narrower screens. */
function startsCollapsed() {
  try {
    const saved = localStorage.getItem(NAV_KEY);
    if (saved) return saved === "icons";
  } catch {
    // Storage is blocked; fall through to the default.
  }
  return window.innerWidth < 1200;
}

/** The trail shown in the header, from the page's own address. */
function crumbsFor(items, { pathname, search }) {
  const at = {
    "/staff/reservations": ["/staff/front-desk", "Reservations"],
    "/staff/new-reservation": ["/staff/front-desk", "New booking"],
    "/staff/operations": ["/staff/rooms", "Housekeeping"],
    "/staff/password": [null, "Change password"],
  }[pathname] || [pathname, new URLSearchParams(search).get("new") === "1" ? "New booking" : ""];
  const page = items.find((i) => i.to === at[0]);
  return [
    { title: "Grand Azure", to: page?.to === "/staff" ? undefined : "/staff" },
    ...(page ? [{ title: page.title, to: at[1] ? page.to : undefined }] : []),
    ...(at[1] ? [{ title: at[1] }] : []),
  ];
}

function DemoRestrictedPage({ title, detail }) {
  return (
    <div className="pms-restricted">
      <h1>{title}</h1>
      <p>{detail}</p>
      <Link className="gx-btn gx-outline" to="/staff">
        Back to Today
      </Link>
    </div>
  );
}

function StaffWorkspaceShell() {
  const { account, isDemo, expiresAt, logout, endDemo } = useSession();
  const nav = useNavigate();
  const location = useLocation();
  const [collapsed, setCollapsed] = useState(startsCollapsed);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [endingDemo, setEndingDemo] = useState(false);
  const mobileToggleRef = useRef(null);
  const topBarRef = useRef(null);
  const [topBarHeight, setTopBarHeight] = useState(66);
  const [noticeDismissed, setNoticeDismissed] = useState(false);
  const [warn10Dismissed, setWarn10Dismissed] = useState(false);
  const [warn1Dismissed, setWarn1Dismissed] = useState(false);
  const [remainingSeconds, setRemainingSeconds] = useState(() =>
    isDemo && expiresAt ? Math.max(0, Math.ceil((expiresAt - Date.now()) / 1000)) : null
  );

  useEffect(() => setMobileOpen(false), [location.pathname]);

  useEffect(() => {
    const el = topBarRef.current;
    if (!el) return;
    const measure = () => {
      const h = Math.ceil(el.getBoundingClientRect().height);
      if (h > 0) setTopBarHeight(h);
    };
    measure();
    if (typeof ResizeObserver === "undefined") {
      window.addEventListener("resize", measure);
      return () => window.removeEventListener("resize", measure);
    }
    const ro = new ResizeObserver(measure);
    ro.observe(el);
    return () => ro.disconnect();
  }, [isDemo, location.pathname]);

  useEffect(() => {
    if (!mobileOpen) return;
    const onKeyDown = (e) => {
      if (e.key === "Escape") {
        setMobileOpen(false);
        mobileToggleRef.current?.focus();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [mobileOpen]);

  useEffect(() => {
    if (!isDemo || !expiresAt) {
      setRemainingSeconds(null);
      return;
    }
    const sync = () => {
      setRemainingSeconds(Math.max(0, Math.ceil((expiresAt - Date.now()) / 1000)));
    };
    sync();
    const interval = setInterval(sync, 1000);
    const onVisible = () => {
      if (!document.hidden) sync();
    };
    document.addEventListener("visibilitychange", onVisible);
    return () => {
      clearInterval(interval);
      document.removeEventListener("visibilitychange", onVisible);
    };
  }, [isDemo, expiresAt]);

  if (!isDemo && account.mustChangePassword) return (
    <div className="ws ws-alone">
      <ChangePassword required />
    </div>
  );

  const canReceive = allowed(reception, account);
  const canInventory = allowed(inventory, account);
  const isAdmin = account.role === "ADMIN";

  const sections = [
    {
      items: [
        { to: "/staff", title: "Today", icon: CalendarDays, end: true, tab: true },
        ...(canReceive
          ? [
              { to: "/staff/front-desk", title: "Front desk", icon: ConciergeBell, tab: true },
              { to: "/staff/guests", title: "Guests", icon: UsersRound },
            ]
          : []),
        ...(canInventory ? [{ to: "/staff/rooms", title: "Rooms", icon: BedDouble, tab: true }] : []),
        { to: "/staff/billing", title: "Billing", icon: Receipt, tab: true },
      ],
    },
    ...(isAdmin
      ? [
          {
            heading: "Manage",
            items: [
              { to: "/staff/reports", title: "Reports", icon: BarChart3 },
              { to: "/staff/prices", title: "Room prices", icon: Tags },
              { to: "/staff/settings", title: "Hotel details", icon: Building },
              { to: "/staff/employees", title: "Staff accounts", icon: UserCog },
              { to: "/staff/audit", title: "Activity log", icon: History },
            ],
          },
        ]
      : []),
  ];
  const tabs = sections.flatMap((s) => s.items).filter((i) => i.tab);
  const booking =
    location.pathname === "/staff/new-reservation" || new URLSearchParams(location.search).get("new") === "1";

  function search(e) {
    e.preventDefault();
    const input = e.currentTarget.elements.q;
    const q = input.value.trim();
    if (!q) return;
    // Kept out of the address bar: this is usually a guest's name.
    nav("/staff/front-desk", { state: { q } });
    input.value = "";
    input.blur();
  }

  function toggleNav() {
    const next = !collapsed;
    setCollapsed(next);
    try {
      localStorage.setItem(NAV_KEY, next ? "icons" : "full");
    } catch {
      // The choice then lasts until the page is reloaded.
    }
  }

  async function handleSignOut() {
    const portalTarget = isAdmin ? "/admin/login" : "/staff/login";
    if (isDemo) {
      if (endingDemo) return;
      setEndingDemo(true);
      await endDemo();
      nav(portalTarget, { replace: true });
      return;
    }
    logout();
    nav(portalTarget, { replace: true });
  }

  const showWarn10 = isDemo && remainingSeconds !== null && remainingSeconds > 60 && remainingSeconds <= 600 && !warn10Dismissed;
  const showWarn1 = isDemo && remainingSeconds !== null && remainingSeconds > 0 && remainingSeconds <= 60 && !warn1Dismissed;
  const nearExpiry = isDemo && remainingSeconds !== null && remainingSeconds <= 600;

  return (
    <div
      className={
        "pms-shell ws" +
        (collapsed ? " pms-collapsed" : "") +
        (mobileOpen ? " pms-mobile-open" : "")
      }
      style={{ "--pms-top-h": `${topBarHeight}px` }}
    >
      <a className="skip-link" href="#staff-main">
        Skip to workspace
      </a>

      {mobileOpen && <div className="pms-nav-backdrop" aria-hidden="true" onClick={() => setMobileOpen(false)} />}

      <WorkspaceSidebar
        sections={sections}
        account={account}
        initials={initials(account.fullName).toUpperCase()}
        workspaceName={account.hotelName || (isAdmin ? "Administration" : "Staff workspace")}
        roleName={(isDemo ? "Demo " : "") + (isAdmin ? "administrator" : "staff")}
        isDemo={isDemo}
        collapsed={collapsed && !mobileOpen}
        onToggle={toggleNav}
        ending={endingDemo}
        onSignOut={handleSignOut}
      />

      <div className="pms-content">
        <WorkspaceHeader
          innerRef={topBarRef}
          crumbs={crumbsFor(sections.flatMap((s) => s.items), location)}
          onSearch={canReceive ? search : null}
          timeLeft={isDemo && remainingSeconds !== null ? formatRemaining(remainingSeconds) : ""}
          nearExpiry={nearExpiry}
          canBook={canReceive && !booking}
        />

        <main className="pms-main" id="staff-main" tabIndex={-1}>
          {isDemo && showWarn1 && (
            <div className="pms-banner error" role="alert">
              <AlertTriangle size={16} aria-hidden="true" />
              <span style={{ flex: "1 1 240px" }}>
                Your demo ends in less than a minute and its data will be deleted.
              </span>
              <button
                type="button"
                className="icon-button"
                aria-label="Dismiss final warning"
                onClick={() => setWarn1Dismissed(true)}
              >
                <X size={14} />
              </button>
            </div>
          )}

          {isDemo && showWarn10 && (
            <div className="pms-banner warn" role="status">
              <AlertTriangle size={16} aria-hidden="true" />
              <span style={{ flex: "1 1 240px" }}>
                Less than 10 minutes left in your demo.
              </span>
              <button
                type="button"
                className="icon-button"
                aria-label="Dismiss 10-minute warning"
                onClick={() => setWarn10Dismissed(true)}
              >
                <X size={14} />
              </button>
            </div>
          )}

          {/* The Today page says this beside its heading. */}
          {isDemo && !noticeDismissed && location.pathname !== "/staff" && (
            <div className="pms-banner info" role="region" aria-label="About this demo">
              <Info size={18} aria-hidden="true" />
              <span style={{ flex: "1 1 240px" }}>
                This is your own demo hotel. Try anything: payments are not real, and everything is deleted when the demo ends.
              </span>
              <button
                type="button"
                className="icon-button"
                aria-label="Dismiss demo workspace notice"
                onClick={() => setNoticeDismissed(true)}
              >
                <X size={14} />
              </button>
            </div>
          )}

          <Routes>
            <Route index element={<TodayPage />} />
            {canReceive && (
              <>
                <Route path="front-desk" element={<FrontDesk />} />
                <Route path="guests" element={<GuestWorkspace />} />
                <Route path="reservations" element={<FrontDesk initialTab="reservations" />} />
                <Route path="new-reservation" element={<FrontDesk initialNewBooking />} />
              </>
            )}
            {canInventory && (
              <>
                <Route path="rooms" element={<RoomsWorkspace initialTab="rooms" />} />
                <Route path="operations" element={<RoomsWorkspace initialTab="housekeeping" />} />
              </>
            )}
            <Route path="billing" element={<BillingDesk />} />
            <Route
              path="smart-tools"
              element={
                <Navigate
                  to={isAdmin ? "/staff/prices" : "/staff/front-desk?new=1"}
                  replace
                />
              }
            />
            {isAdmin && (
              <>
                <Route path="employees" element={<StaffDirectory />} />
                <Route
                  path="reports"
                  element={<ReportsWorkspace />}
                />
                <Route path="prices" element={<PricesWorkspace />} />
                <Route path="settings" element={<HotelDetails />} />
                <Route path="audit" element={<ActivityLog />} />
              </>
            )}
            <Route
              path="password"
              element={
                isDemo ? (
                  <DemoRestrictedPage
                    title="There is no password in the demo"
                    detail="Demo accounts are temporary, so there is nothing to change here."
                  />
                ) : (
                  <ChangePassword />
                )
              }
            />
            <Route path="*" element={<Navigate to="/staff" replace />} />
          </Routes>
        </main>
      </div>

      <nav className="pms-tabbar" aria-label="Quick navigation">
        {tabs.map(({ to, title, icon: Icon, end }) => (
          <NavLink key={to} end={Boolean(end)} to={to}>
            <Icon size={21} aria-hidden="true" />
            {title}
          </NavLink>
        ))}
        <button
          ref={mobileToggleRef}
          type="button"
          aria-expanded={mobileOpen}
          aria-controls="pms-navigation"
          onClick={() => setMobileOpen((v) => !v)}
        >
          {mobileOpen ? <X size={21} aria-hidden="true" /> : <Menu size={21} aria-hidden="true" />}
          {mobileOpen ? "Close" : "More"}
        </button>
      </nav>
    </div>
  );
}

export default function StaffWorkspace() {
  const { account, restoring, sessionKey } = useSession();

  if (restoring) {
    return (
      <div className="pms-restore-wrap" role="status" aria-live="polite">
        <p>Opening the front desk…</p>
      </div>
    );
  }

  if (!account) return <Navigate to="/login" replace />;

  return <StaffWorkspaceShell key={sessionKey} />;
}
