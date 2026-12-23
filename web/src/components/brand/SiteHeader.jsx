import { useEffect, useRef, useState } from "react";
import { Link, useLocation } from "react-router-dom";
import { Menu, X } from "lucide-react";
import { ThemeButton } from "../ui/ThemeToggle.jsx";
import { BrandName } from "./Crest.jsx";

const HOME_LINKS = [
  ["/#overview", "Overview"],
  ["/#features", "Features"],
  ["/#how", "How it works"],
  ["/#demo", "Demo"],
];

/** The navy bar on every public page. `auth` is the sign-in page being shown, if any. */
export function SiteHeader({ auth }) {
  const [open, setOpen] = useState(false);
  const location = useLocation();
  const toggle = useRef(null);
  useEffect(() => setOpen(false), [location]);

  const links = auth
    ? [["/", "Home"], ["/#features", "Features"], auth === "new" ? ["/admin/login", "Sign in"] : ["/signup", "Create admin account"]]
    : HOME_LINKS;

  return (
    <header
      className={"site-header" + (open ? " is-open" : "")}
      onKeyDown={(e) => {
        if (e.key === "Escape" && open) {
          setOpen(false);
          toggle.current?.focus();
        }
      }}
    >
      <div className="site-width site-header-inner">
        <Link to="/" aria-label="Grand Azure, home">
          <BrandName />
        </Link>
        <nav className="site-nav" id="site-nav" aria-label="Main">
          {links.map(([to, text]) => (
            <Link key={to} to={to} onClick={() => setOpen(false)}>
              {text}
            </Link>
          ))}
          {!auth && (
            <span className="site-nav-ways">
              <Link className="ga-btn ga-ghost" to="/staff/login">
                Staff sign in
              </Link>
              <Link className="ga-btn ga-gold" to="/admin/login">
                Admin sign in
              </Link>
            </span>
          )}
        </nav>
        <ThemeButton />
        <button
          ref={toggle}
          type="button"
          className="icon-button site-menu"
          aria-expanded={open}
          aria-controls="site-nav"
          aria-label={open ? "Close menu" : "Open menu"}
          onClick={() => setOpen((v) => !v)}
        >
          {open ? <X size={22} aria-hidden="true" /> : <Menu size={22} aria-hidden="true" />}
        </button>
      </div>
    </header>
  );
}
