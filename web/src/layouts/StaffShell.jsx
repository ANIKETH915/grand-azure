import AdvancedWorkspace from "../pages/staff/advanced/AdvancedModuleHost.jsx";
import { useEffect, useRef, useState } from "react";
import { Link, NavLink, Navigate, Route, Routes, useNavigate, useLocation } from "react-router-dom";
import {
  LayoutDashboard,
  UsersRound,
  BedDouble,
  LogOut,
  Menu,
  DoorOpen,
  Receipt,
  BarChart3,
  UserCog,
  History,
  KeyRound,
  Calendar,
  ExternalLink,
  Clock,
  Info,
  AlertTriangle,
  ShieldAlert,
  X,
} from "lucide-react";
import { StaffAccounts } from "../pages/staff/StaffAccountsPage.jsx";
import { StaffAudit } from "../pages/staff/AuditHistoryPage.jsx";
import { ChangePassword } from "../pages/staff/ChangePasswordPage.jsx";
import { DEMO_WORKSPACE_NOTICE, useSession } from "../context/SessionContext.jsx";
import { ThemeButton } from "../components/ui/ThemeToggle.jsx";
import { label } from "../services/apiClient.js";
import { hotelToday } from "../utils/stay.js";
import { reception, inventory, allowed } from "../components/staff/workspaceConstants.js";
import { formatDate } from "../utils/displayDate.js";
import { Overview } from "../pages/staff/OverviewPage.jsx";
import { FrontDesk } from "../pages/staff/FrontDeskPage.jsx";
import { Guests } from "../pages/staff/GuestsPage.jsx";
import { Rooms } from "../pages/staff/RoomsPage.jsx";
import { BillingWorkspace } from "../pages/staff/BillingPage.jsx";

function initials(name) {
  const parts = String(name || "GA").trim().split(/\s+/);
  return (parts[0]?.[0] || "G") + (parts[1]?.[0] || parts[0]?.[1] || "");
}

function formatRemaining(seconds) {
  const s = Math.max(0, Math.floor(seconds));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = s % 60;
  return [h, m, sec].map((v) => String(v).padStart(2, "0")).join(":");
}

function DemoRestrictedPage({ title, detail }) {
  return (
    <section className="pms-panel" style={{ display: "grid", gap: "12px", maxWidth: "62ch" }}>
      <div className="pms-banner error" style={{ margin: 0 }}>
        <ShieldAlert size={18} aria-hidden="true" />
        <strong>{title}</strong>
      </div>
      <p className="pms-note" style={{ margin: 0 }}>
        {detail}
      </p>
      <div>
        <Link className="gx-btn gx-outline" to="/staff">
          Return to Dashboard
        </Link>
      </div>
    </section>
  );
}

function StaffWorkspaceShell() {
  const { account, isDemo, expiresAt, logout, endDemo } = useSession();
  const nav = useNavigate();
  const location = useLocation();
  const [collapsed, setCollapsed] = useState(false);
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

  if (!isDemo && account.mustChangePassword) return <ChangePassword required />;

  const canReceive = allowed(reception, account);
  const canInventory = allowed(inventory, account);
  const isAdmin = account.role === "ADMIN";

  const sections = [
    {
      heading: "Operations",
      items: [
        { to: "/staff", title: "Dashboard", icon: LayoutDashboard, end: true },
        ...(canReceive
          ? [
              { to: "/staff/front-desk", title: "Front Desk", icon: DoorOpen },
              { to: "/staff/guests", title: "Guests", icon: UsersRound },
            ]
          : []),
        ...(canInventory ? [{ to: "/staff/rooms", title: "Rooms & Operations", icon: BedDouble }] : []),
        { to: "/staff/billing", title: "Billing & Payments", icon: Receipt },
      ],
    },
    ...(isAdmin
      ? [
          {
            heading: "Administration",
            items: [
              ...(!isDemo ? [{ to: "/staff/employees", title: "Staff Management", icon: UserCog }] : []),
              { to: "/staff/reports", title: "Reports & Settings", icon: BarChart3 },
              { to: "/staff/audit", title: "Audit History", icon: History },
            ],
          },
        ]
      : []),
  ];

  const allLinks = sections.flatMap((s) => s.items);
  const current =
    location.pathname === "/staff/password"
      ? isDemo
        ? "Demo Mode"
        : "My Account & Security"
      : location.pathname === "/staff/reservations" || location.pathname === "/staff/new-reservation"
        ? "Front Desk"
        : location.pathname === "/staff/operations"
          ? "Rooms & Operations"
          : allLinks.find((l) => l.to === location.pathname)?.title || "Hotel Operations";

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
        "pms-shell" +
        (collapsed ? " pms-collapsed" : "") +
        (mobileOpen ? " pms-mobile-open" : "")
      }
      style={{ "--pms-top-h": `${topBarHeight}px` }}
    >
      <a className="skip-link" href="#staff-main">
        Skip to workspace
      </a>

      {mobileOpen && (
        <div
          className="pms-nav-backdrop"
          aria-hidden="true"
          onClick={() => setMobileOpen(false)}
        />
      )}

      <aside className="pms-nav" id="pms-navigation">
        <Link className="brand pms-brand" to="/staff">
          <img src="/brand.svg" width="34" height="34" alt="" />
          <span>
            GRAND AZURE
            <small>HOTEL MANAGEMENT SYSTEM</small>
          </span>
        </Link>

        <nav className="pms-nav-groups" aria-label="Main workspace navigation">
          {sections.map((sec) => (
            <div className="pms-nav-group" key={sec.heading}>
              <div className="pms-nav-caption">{sec.heading}</div>
              {sec.items.map(({ to, title, icon: Icon, end }) => (
                <NavLink key={to} end={Boolean(end)} to={to} title={title} aria-label={title}>
                  <Icon size={18} aria-hidden="true" />
                  <span>{title}</span>
                </NavLink>
              ))}
            </div>
          ))}
        </nav>

        <div className="pms-sidebar-footer">
          <div className="pms-sidebar-account">
            <span className="pms-avatar" aria-hidden="true">
              {initials(account.fullName).toUpperCase()}
            </span>
            <div style={{ minWidth: 0 }}>
              <strong>{account.fullName}</strong>
              <small>{isDemo ? `Demo · ${label(account.role)}` : label(account.role)}</small>
            </div>
          </div>
          <div className="pms-sidebar-footer-links">
            {!isDemo && (
              <Link to="/staff/password" className="pms-sidebar-footer-btn">
                <KeyRound size={14} aria-hidden="true" />
                <span>My Account · Change Password</span>
              </Link>
            )}
            <button
              type="button"
              className="pms-sidebar-footer-btn"
              disabled={endingDemo}
              onClick={handleSignOut}
            >
              <LogOut size={14} aria-hidden="true" />
              <span>{isDemo ? (endingDemo ? "Ending Demo…" : "End Demo") : "Sign Out"}</span>
            </button>
            <Link to="/" className="pms-public-link">
              <span>Public overview</span>
              <ExternalLink size={13} aria-hidden="true" />
            </Link>
          </div>
        </div>
      </aside>

      <div className="pms-content">
        <header className="pms-top" ref={topBarRef}>
          <div className="pms-top-left">
            <button
              className="pms-collapse icon-button"
              type="button"
              aria-label={collapsed ? "Open menu" : "Close menu"}
              title={collapsed ? "Open menu" : "Close menu"}
              aria-expanded={!collapsed}
              aria-controls="pms-navigation"
              onClick={() => setCollapsed((v) => !v)}
            >
              <Menu size={18} aria-hidden="true" />
            </button>
            <button
              ref={mobileToggleRef}
              className="pms-mobile-toggle icon-button"
              type="button"
              aria-label={mobileOpen ? "Close menu" : "Open menu"}
              title={mobileOpen ? "Close menu" : "Open menu"}
              aria-expanded={mobileOpen}
              aria-controls="pms-navigation"
              onClick={() => setMobileOpen((v) => !v)}
            >
              <Menu size={19} aria-hidden="true" />
            </button>
            <div className="pms-top-title">
              <strong>{current}</strong>
            </div>
          </div>

          <div className="pms-top-right">
            {isDemo && remainingSeconds !== null && (
              <span
                className={"pms-demo-timer" + (nearExpiry ? " near-expiry" : "")}
                role="timer"
                aria-label={`Demo Mode ${formatRemaining(remainingSeconds)} remaining`}
              >
                <Clock size={14} aria-hidden="true" />
                <span>Demo Mode | {formatRemaining(remainingSeconds)} remaining</span>
              </span>
            )}
            <span className="pms-header-date">
              <Calendar size={14} aria-hidden="true" />
              {formatDate(hotelToday())}
            </span>
            <ThemeButton />
            {isDemo ? (
              <div className="pms-user-chip" title="Temporary Demo Account">
                <span className="pms-avatar" aria-hidden="true">
                  {initials(account.fullName).toUpperCase()}
                </span>
                <div className="pms-profile">
                  <strong>{account.fullName}</strong>
                  <small>Demo {label(account.role)}</small>
                </div>
              </div>
            ) : (
              <Link
                to="/staff/password"
                className="pms-user-chip"
                title="My Account & Change Password"
              >
                <span className="pms-avatar" aria-hidden="true">
                  {initials(account.fullName).toUpperCase()}
                </span>
                <div className="pms-profile">
                  <strong>{account.fullName}</strong>
                  <small>{label(account.role)}</small>
                </div>
              </Link>
            )}
            <button
              type="button"
              className="gx-btn gx-outline pms-signout"
              aria-label={isDemo ? (endingDemo ? "Ending Demo" : "End Demo") : "Sign out"}
              title={isDemo ? "End Demo" : "Sign out"}
              disabled={endingDemo}
              onClick={handleSignOut}
            >
              <LogOut size={15} aria-hidden="true" />
              <span>{isDemo ? (endingDemo ? "Ending…" : "End Demo") : "Sign out"}</span>
            </button>
          </div>
        </header>

        <main className="gx-page pms-main" id="staff-main" tabIndex={-1}>
          {isDemo && showWarn1 && (
            <div className="pms-banner error" role="alert">
              <AlertTriangle size={16} aria-hidden="true" />
              <span style={{ flex: "1 1 240px" }}>
                Final warning: less than 1 minute remains before your temporary demo workspace expires and all demo data is deleted.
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
                Demo notice: less than 10 minutes remain in your temporary 2-hour demo session.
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

          {isDemo && !noticeDismissed && (
            <div className="pms-banner pms-demo-notice" role="region" aria-label="Temporary demo workspace notice">
              <Info size={16} aria-hidden="true" style={{ flex: "none" }} />
              <div className="pms-demo-notice-copy">
                <p>{DEMO_WORKSPACE_NOTICE}</p>
                <small>All payments and invoices in Demo Mode are simulations with no real financial charges.</small>
              </div>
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
            <Route index element={<Overview />} />
            {canReceive && (
              <>
                <Route path="front-desk" element={<FrontDesk />} />
                <Route path="guests" element={<Guests />} />
                <Route path="reservations" element={<FrontDesk initialTab="reservations" />} />
                <Route path="new-reservation" element={<FrontDesk initialNewBooking />} />
              </>
            )}
            {canInventory && (
              <>
                <Route path="rooms" element={<Rooms />} />
                <Route path="operations" element={<Rooms initialTab="housekeeping" />} />
              </>
            )}
            <Route path="billing" element={<BillingWorkspace />} />
            <Route
              path="smart-tools"
              element={
                <Navigate
                  to={isAdmin ? "/staff/reports" : "/staff/front-desk?new=1"}
                  replace
                />
              }
            />
            {isAdmin && (
              <>
                <Route
                  path="employees"
                  element={
                    isDemo ? (
                      <DemoRestrictedPage
                        title="Staff Account Administration Unavailable in Demo Mode"
                        detail="Creating, editing, and resetting hotel employee accounts are disabled in Demo Mode to keep temporary workspaces isolated."
                      />
                    ) : (
                      <StaffAccounts />
                    )
                  }
                />
                <Route
                  path="reports"
                  element={<AdvancedWorkspace key="reports" group="Reports & settings" />}
                />
                <Route path="audit" element={<StaffAudit />} />
              </>
            )}
            <Route
              path="password"
              element={
                isDemo ? (
                  <DemoRestrictedPage
                    title="Password Management Unavailable in Demo Mode"
                    detail="Demo accounts use temporary credentials tied to your 2-hour sandbox and cannot modify passwords."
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
    </div>
  );
}

export default function StaffWorkspace() {
  const { account, restoring, sessionKey } = useSession();

  if (restoring) {
    return (
      <div className="pms-restore-wrap" role="status" aria-live="polite">
        <div className="pms-panel" style={{ maxWidth: "420px", textAlign: "center" }}>
          <p className="pms-loading" style={{ margin: 0 }}>
            Verifying active workspace session…
          </p>
        </div>
      </div>
    );
  }

  if (!account) return <Navigate to="/login" replace />;

  return <StaffWorkspaceShell key={sessionKey} />;
}
