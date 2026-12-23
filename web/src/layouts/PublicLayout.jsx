import { useEffect, useRef } from "react";
import { Link, Outlet, useLocation } from "react-router-dom";
import { BrandName } from "../components/brand/Crest.jsx";
import { SiteHeader } from "../components/brand/SiteHeader.jsx";

const FOOTER = [
  ["Sign in", [["/staff/login", "Staff"], ["/admin/login", "Administrator"], ["/signup", "Create admin account"]]],
  ["What it does", [["/#overview", "Overview"], ["/#features", "Features"], ["/#how", "A stay, step by step"]]],
  ["See it", [["/#screens", "The Today screen"], ["/#workspaces", "Staff and admin"], ["/#demo", "Try the demo"]]],
];

export default function PublicLayout() {
  const location = useLocation();
  const main = useRef(null);
  const previous = useRef(location.pathname);

  useEffect(() => {
    if (location.hash) {
      document.getElementById(location.hash.slice(1))?.scrollIntoView();
    } else if (previous.current !== location.pathname) {
      window.scrollTo(0, 0);
      main.current?.focus({ preventScroll: true });
    }
    previous.current = location.pathname;
  }, [location]);

  return (
    <div className="site">
      <a className="skip-link" href="#main">
        Skip to content
      </a>
      <SiteHeader />

      <main id="main" ref={main} tabIndex={-1}>
        <Outlet />
      </main>

      <footer className="site-footer">
        <div className="site-width site-footer-inner">
          <div>
            <BrandName size={54} />
            <p>Bookings, rooms and bills for the people who run the hotel. Guests book through reception.</p>
          </div>
          {FOOTER.map(([title, links]) => (
            <nav key={title} aria-label={title}>
              <h2>{title}</h2>
              {links.map(([to, text]) => (
                <Link key={to} to={to}>
                  {text}
                </Link>
              ))}
            </nav>
          ))}
        </div>
        <p className="site-width site-footer-note">Grand Azure Hotel Management System. For hotel staff only.</p>
      </footer>
    </div>
  );
}
