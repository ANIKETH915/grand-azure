import { useEffect, useState, useRef } from "react";
import { Link, NavLink, Outlet, useLocation } from "react-router-dom";
import { Moon, Sun, Menu, X } from "lucide-react";

const landingLinks = [
  ["#overview", "Overview"],
  ["#about", "About"],
];

function LandingFooter() {
  return (
    <footer className="ga-footer">
      <div className="ga-footer-inner ga-content">
        <div className="ga-footer-brand-col">
          <a className="brand" href="#overview" aria-label="Grand Azure overview">
            <img src="/brand.svg" alt="" width="38" height="38" />
            <span>
              GRAND AZURE
              <small>HOTEL MANAGEMENT SYSTEM</small>
            </span>
          </a>
          <p className="ga-footer-summary">
            Internal hotel property management workspace for authorized Grand Azure administrators and staff.
          </p>
        </div>

        <nav className="ga-footer-nav" aria-label="Footer navigation">
          <a href="#overview">Overview</a>
          <a href="#about">About</a>
          <Link to="/staff/login">Staff Sign In</Link>
          <Link to="/admin/login">Admin Sign In</Link>
        </nav>
      </div>

      <div className="ga-footer-bottom">
        <p className="ga-footer-disclosure ga-content">
          Grand Azure · Hotel Management System · Internal staff workspace. Visuals are illustrative.
        </p>
      </div>
    </footer>
  );
}

function initialTheme() {
  try {
    return localStorage.getItem("ga-theme") === "dark" ? "dark" : "light";
  } catch {
    return "light";
  }
}

export default function PublicLayout() {
  const [theme, setTheme] = useState(initialTheme);
  const [menu, setMenu] = useState(false);
  const location = useLocation();
  const main = useRef(null);
  const previous = useRef(location.pathname);
  const menuButton = useRef(null);
  const headerRef = useRef(null);
  const landing = location.pathname === "/";

  useEffect(() => {
    document.documentElement.dataset.theme = theme;
    try {
      localStorage.setItem("ga-theme", theme);
    } catch {}
  }, [theme]);

  useEffect(() => {
    setMenu(false);
    if (location.hash) {
      const target = document.getElementById(location.hash.slice(1));
      if (target) target.scrollIntoView();
      previous.current = location.pathname;
      return;
    }
    if (previous.current !== location.pathname) {
      window.scrollTo(0, 0);
      main.current?.focus({ preventScroll: true });
      previous.current = location.pathname;
    }
  }, [location.pathname, location.hash]);

  useEffect(() => {
    const mq = window.matchMedia("(min-width: 861px)");
    const handleChange = (e) => {
      if (e.matches) setMenu(false);
    };
    mq.addEventListener("change", handleChange);
    return () => mq.removeEventListener("change", handleChange);
  }, []);

  useEffect(() => {
    if (!menu) return;
    const handlePointerDown = (e) => {
      if (headerRef.current && !headerRef.current.contains(e.target)) {
        setMenu(false);
      }
    };
    document.addEventListener("pointerdown", handlePointerDown);
    return () => document.removeEventListener("pointerdown", handlePointerDown);
  }, [menu]);

  const fallbackLinks = [
    ["/", "Overview"],
    ["/staff/login", "Staff Sign In"],
    ["/admin/login", "Admin Sign In"],
  ];

  return (
    <div
      className={`site${landing ? " ga-landing" : ""}`}
      onKeyDown={(e) => {
        if (e.key === "Escape" && menu) {
          setMenu(false);
          menuButton.current?.focus();
        }
      }}
    >
      <a className="skip-link" href="#main">
        Skip to content
      </a>

      <header ref={headerRef} className="site-header">
        <div className="header-inner">
          <Link className="brand" to="/" aria-label="Grand Azure home">
            <img src="/brand.svg" alt="" width="38" height="38" />
            <span>
              GRAND AZURE
              <small>HOTEL MANAGEMENT SYSTEM</small>
            </span>
          </Link>

          {landing ? (
            <div className="ga-lp-header-end">
              <nav
                id="site-navigation"
                className={`ga-lp-nav${menu ? " open" : ""}`}
                aria-label="Main navigation"
              >
                {landingLinks.map(([href, label]) => (
                  <a href={href} key={href} onClick={() => setMenu(false)}>
                    {label}
                  </a>
                ))}
                <Link
                  className="ga-lp-nav-secondary"
                  to="/staff/login"
                  onClick={() => setMenu(false)}
                >
                  Staff Sign In
                </Link>
                <Link
                  className="ga-lp-nav-signin"
                  to="/admin/login"
                  onClick={() => setMenu(false)}
                >
                  Admin Sign In
                </Link>
              </nav>

              <div className="ga-lp-header-controls">
                <button
                  className="icon-button"
                  type="button"
                  onClick={() => setTheme((t) => (t === "light" ? "dark" : "light"))}
                  aria-label={theme === "light" ? "Switch to dark theme" : "Switch to light theme"}
                >
                  {theme === "light" ? <Moon size={19} /> : <Sun size={19} />}
                </button>
                <button
                  ref={menuButton}
                  className="icon-button mobile-menu"
                  type="button"
                  aria-expanded={menu}
                  aria-controls="site-navigation"
                  aria-label={menu ? "Close navigation" : "Open navigation"}
                  onClick={() => setMenu((v) => !v)}
                >
                  {menu ? <X size={21} /> : <Menu size={21} />}
                </button>
              </div>
            </div>
          ) : (
            <>
              <nav
                id="site-navigation"
                className={`navigation ${menu ? "open" : ""}`}
                aria-label="Main navigation"
              >
                {fallbackLinks.map(([to, label]) => (
                  <NavLink key={to} to={to} end={to === "/"} onClick={() => setMenu(false)}>
                    {label}
                  </NavLink>
                ))}
              </nav>
              <div className="header-actions">
                <button
                  className="icon-button"
                  type="button"
                  onClick={() => setTheme((t) => (t === "light" ? "dark" : "light"))}
                  aria-label={theme === "light" ? "Switch to dark theme" : "Switch to light theme"}
                >
                  {theme === "light" ? <Moon size={20} /> : <Sun size={20} />}
                </button>
                <button
                  ref={menuButton}
                  className="icon-button mobile-menu"
                  type="button"
                  aria-expanded={menu}
                  aria-controls="site-navigation"
                  aria-label={menu ? "Close navigation" : "Open navigation"}
                  onClick={() => setMenu((v) => !v)}
                >
                  {menu ? <X size={22} /> : <Menu size={22} />}
                </button>
              </div>
            </>
          )}
        </div>
      </header>

      <main id="main" ref={main} tabIndex={-1}>
        <Outlet />
      </main>

      {landing ? (
        <LandingFooter />
      ) : (
        <footer className="site-footer">
          <div className="footer-inner">
            <div>
              <Link className="footer-brand" to="/">
                Grand Azure
              </Link>
              <p>Internal hotel property management workspace.</p>
            </div>
            <div className="footer-links">
              <Link to="/#about">About</Link>
              <Link to="/staff/login">Staff Sign In</Link>
              <Link to="/admin/login">Admin Sign In</Link>
            </div>
            <small>Authorized hotel operations · Imagery is illustrative.</small>
          </div>
        </footer>
      )}
    </div>
  );
}
