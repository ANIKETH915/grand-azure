import { Fragment } from "react";
import { Link } from "react-router-dom";
import { ChevronRight, Clock, Plus, Search } from "lucide-react";
import { ThemeButton } from "../ui/ThemeToggle.jsx";

/** Where you are: the last crumb is the page on screen. */
export function Breadcrumbs({ items }) {
  return (
    <nav className="ws-crumbs" aria-label="Breadcrumb">
      <ol>
        {items.map(({ title, to }, i) => (
          <Fragment key={title}>
            {i > 0 && (
              <li aria-hidden="true">
                <ChevronRight size={13} />
              </li>
            )}
            <li>{to ? <Link to={to}>{title}</Link> : <span aria-current={i === items.length - 1 ? "page" : undefined}>{title}</span>}</li>
          </Fragment>
        ))}
      </ol>
    </nav>
  );
}

export function WorkspaceHeader({ innerRef, crumbs, onSearch, timeLeft, nearExpiry, canBook }) {
  return (
    <header className="pms-top ws-top" ref={innerRef}>
      <Breadcrumbs items={crumbs} />
      {onSearch && (
        <form className="pms-search" role="search" onSubmit={onSearch}>
          <Search size={17} aria-hidden="true" />
          <input
            name="q"
            type="search"
            autoComplete="off"
            aria-label="Find a booking by guest, room or number"
            placeholder="Find a guest, room or booking"
          />
        </form>
      )}
      <div className="pms-top-right">
        {timeLeft && (
          <span className={"pms-demo-timer" + (nearExpiry ? " near-expiry" : "")} role="timer">
            <Clock size={15} aria-hidden="true" />
            <span>
              <span className="pms-wide-only">Demo ends in </span>
              {timeLeft}
            </span>
          </span>
        )}
        <ThemeButton />
        {canBook && (
          <Link className="gx-btn gx-gold" to="/staff/front-desk?new=1" aria-label="New booking">
            <Plus size={18} aria-hidden="true" />
            <span className="pms-wide-only">New booking</span>
          </Link>
        )}
      </div>
    </header>
  );
}
