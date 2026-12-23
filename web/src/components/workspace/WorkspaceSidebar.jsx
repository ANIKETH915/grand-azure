import { Link, NavLink } from "react-router-dom";
import { motion } from "motion/react";
import { ChevronsLeft, KeyRound, LogOut } from "lucide-react";
import { MONOGRAM } from "../brand/Crest.jsx";
import { useTooltip } from "./Tooltip.jsx";

/** The hotel's monogram under a doorway arch. */
export function ArchEmblem() {
  return (
    <svg className="ws-emblem" viewBox="0 0 84 104" fill="none" stroke="currentColor" aria-hidden="true">
      <path d="M3 101V40a39 39 0 0 1 78 0v61z" strokeWidth="1.5" />
      <path d="M8 96V40a34 34 0 0 1 68 0v56z" strokeWidth=".8" />
      <path d="M3 40h5M76 40h5M39.500 1h5l1.500 5h-8z" strokeWidth="1" />
      <path d="M3 90h5M76 90h5M14 101v-5M70 101v-5" strokeWidth=".8" />
      <path d={MONOGRAM} transform="translate(-31 -20) scale(1.52)" fill="currentColor" stroke="none" />
    </svg>
  );
}

function Rule() {
  return (
    <div className="ws-rule" aria-hidden="true">
      <i />
    </div>
  );
}

export function WorkspaceSidebar({ sections, account, initials, workspaceName, roleName, isDemo, collapsed, onToggle, ending, onSignOut }) {
  const { tip, bubble, hide } = useTooltip("right");
  const hint = (text) => (collapsed ? tip(text, text) : {});
  const leave = isDemo ? "End demo" : "Sign out";

  return (
    <aside className="pms-nav ws-nav" id="pms-navigation">
      <span className="ws-frame" aria-hidden="true" />
      <button
        className="pms-collapse ws-collapse"
        type="button"
        aria-label={collapsed ? "Expand menu" : "Shrink menu"}
        aria-expanded={!collapsed}
        onClick={() => {
          hide();
          onToggle();
        }}
        {...hint("Expand menu")}
      >
        <ChevronsLeft size={19} aria-hidden="true" />
      </button>

      <Link className="ws-brand" to="/staff" aria-label={`Grand Azure, ${workspaceName.toLowerCase()}, today`}>
        <ArchEmblem />
        <span className="ws-brand-text">
          <b>Grand Azure</b>
          <small>{workspaceName}</small>
        </span>
      </Link>
      <Rule />

      <nav aria-label="Workspace">
        {sections.map((sec) => (
          <ul key={sec.heading || "main"} className={sec.heading ? "is-manage" : undefined} aria-label={sec.heading}>
            {sec.items.map(({ to, title, icon: Icon, end }) => (
              <li key={to}>
                <NavLink end={Boolean(end)} to={to} aria-label={title} {...hint(title)}>
                  {({ isActive }) => (
                    <>
                      {isActive && (
                        <motion.i
                          className="ws-active"
                          layoutId="ws-active"
                          transition={{ duration: 0.22, ease: [0.2, 0.7, 0.2, 1] }}
                          aria-hidden="true"
                        />
                      )}
                      <Icon size={20} strokeWidth={1.7} aria-hidden="true" />
                      <span>{title}</span>
                    </>
                  )}
                </NavLink>
              </li>
            ))}
          </ul>
        ))}
      </nav>

      <div className="ws-account">
        <Rule />
        <div className="ws-card">
          <div className="ws-person" {...hint(`${account.fullName}, ${roleName}`)}>
            <span className="ws-avatar" aria-hidden="true">
              {initials}
            </span>
            <span className="ws-person-text">
              <strong>{account.fullName}</strong>
              <small>{roleName}</small>
            </span>
          </div>
          <div className="ws-card-actions">
            {!isDemo && (
              <NavLink to="/staff/password" aria-label="Change password" {...hint("Change password")}>
                <KeyRound size={16} aria-hidden="true" />
                <span>Password</span>
              </NavLink>
            )}
            <button type="button" disabled={ending} aria-label={leave} onClick={onSignOut} {...hint(leave)}>
              <LogOut size={16} aria-hidden="true" />
              <span>{ending ? "Ending demo…" : leave}</span>
            </button>
          </div>
        </div>
      </div>
      {bubble}
    </aside>
  );
}
