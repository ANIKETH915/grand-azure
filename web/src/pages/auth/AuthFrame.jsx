import { Link, NavLink } from "react-router-dom";
import { Crest } from "../../components/brand/Crest.jsx";
import { SiteHeader } from "../../components/brand/SiteHeader.jsx";
import { Hall } from "./AuthPicture.jsx";

const PORTALS = [
  { mode: "staff", to: "/staff/login", text: "Staff" },
  { mode: "admin", to: "/admin/login", text: "Administrator" },
];

/** Sign in and sign up share this: the hotel's hall, the card with the form, and a paper card beside it. */
export function AuthFrame({ mode, aside, children }) {
  const at = PORTALS.findIndex((p) => p.mode === mode);
  return (
    <div className={`gx-auth gk-${mode}`}>
      <SiteHeader auth={mode} />
      <div className="gk-stage">
        <div className="gk-hall" aria-hidden="true">
          <Hall mode={mode} />
        </div>
        {mode !== "new" && (
          <nav className="gk-door-links" aria-hidden="true">
            {PORTALS.map((p) => (
              <Link key={p.mode} to={p.to} tabIndex={-1} />
            ))}
          </nav>
        )}
        <main className="gk-main">
          <section className="gk-card">
            <Crest size={74} className="gk-crest" />
            {mode !== "new" && (
              <nav className="gk-portals" aria-label="Choose your entrance" style={{ "--at": at }}>
                {at >= 0 && <span className="gk-portal-mark" aria-hidden="true" />}
                {PORTALS.map((p) => (
                  <NavLink key={p.mode} to={p.to}>
                    {p.text}
                  </NavLink>
                ))}
              </nav>
            )}
            <div className="gk-body" key={mode}>
              {children}
            </div>
          </section>
          {aside}
        </main>
      </div>
    </div>
  );
}
