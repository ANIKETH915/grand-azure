import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { ArrowRight, ChevronLeft, ChevronRight, RefreshCw, Search, UserPlus, UsersRound } from "lucide-react";
import { DetailPane, Empty, pickWithArrows } from "../frontdesk/parts.jsx";
import { DataState } from "../workspace/Panel.jsx";
import { SampleBadge } from "../staff/WorkspaceUI.jsx";
import { Connector } from "./Connector.jsx";
import { bookRoomPath, CornerMotif, GuestContact, GuestMonogram, profilePath } from "./parts.jsx";

const guestsText = (n) => `${n.toLocaleString("en-IN")} ${n === 1 ? "guest" : "guests"}`;

function Toolbar({ dir }) {
  const count = !dir.total || dir.error ? "" : dir.searched ? `${guestsText(dir.total)} found. ` : `${guestsText(dir.total)}. `;
  return (
    <header className="gs-head">
      <div>
        <h1>Guest registry</h1>
        {(!dir.rows || dir.rows.length > 0) && <p>{count}Choose a guest to see their details or book a room.</p>}
      </div>
      <div className="gs-tools">
        <label className="fd-filter is-wide">
          <Search size={17} aria-hidden="true" />
          <input
            type="search"
            maxLength={120}
            aria-label="Find a guest"
            placeholder="Name, email or phone"
            value={dir.search}
            onChange={(e) => dir.setSearch(e.target.value)}
          />
        </label>
        <button type="button" className="icon-button" aria-label="Refresh guests" title="Refresh" onClick={dir.reload}>
          <RefreshCw size={18} className={dir.loading ? "is-turning" : ""} aria-hidden="true" />
        </button>
        <Link className="gx-btn gx-gold" to="/staff/guests?add=1">
          <UserPlus size={18} aria-hidden="true" /> Add guest
        </Link>
      </div>
    </header>
  );
}

function Entry({ guest, on, isNew, onPick }) {
  return (
    <li>
      <button
        type="button"
        data-pick={guest.customerId}
        className={"gs-entry" + (on ? " is-on" : "")}
        aria-current={on ? "true" : undefined}
        onClick={onPick}
      >
        <GuestMonogram name={guest.fullName} />
        <span className="gs-entry-text">
          <strong>
            {guest.fullName} {isNew && <span className="ws-chip is-good">Just added</span>}{" "}
            <SampleBadge kind="guests" id={guest.customerId} />
          </strong>
          <span className="gs-entry-facts">
            {guest.address && <span className="is-address">{guest.address}</span>}
            <span>{guest.phone || "No phone"}</span>
            <span>{guest.email}</span>
          </span>
        </span>
        <ArrowRight size={18} aria-hidden="true" />
      </button>
    </li>
  );
}

function Pagination({ dir }) {
  const last = dir.offset + dir.listed;
  return (
    <nav className="gs-pager" aria-label="Guest pages">
      <span role="status">
        {dir.loading
          ? "Loading…"
          : dir.listed
            ? `${dir.offset + 1}–${last}${dir.total !== null ? ` of ${guestsText(dir.total)}` : ""}`
            : "No more guests"}
      </span>
      {(dir.offset > 0 || dir.hasNext) && (
        <span>
          <button type="button" className="icon-button" aria-label="Previous page" disabled={!dir.offset || dir.loading} onClick={dir.previous}>
            <ChevronLeft size={18} aria-hidden="true" />
          </button>
          <b>Page {dir.offset / 50 + 1}</b>
          <button type="button" className="icon-button" aria-label="Next page" disabled={!dir.hasNext} onClick={dir.next}>
            <ChevronRight size={18} aria-hidden="true" />
          </button>
        </span>
      )}
    </nav>
  );
}

/** The signature paper: a navy cover with the guest's monogram over their contact details. */
function IdentityDocument({ guest }) {
  return (
    <article className="gs-doc">
      <header>
        <CornerMotif side="left" />
        <CornerMotif />
        <GuestMonogram name={guest.fullName} size="l" />
        <h2>{guest.fullName}</h2>
        <p>
          Guest #{guest.customerId} <SampleBadge kind="guests" id={guest.customerId} />
        </p>
      </header>
      <GuestContact guest={guest} />
      <div className="gs-doc-actions">
        <Link className="gx-btn gx-gold" to={bookRoomPath(guest)}>
          Book a room
        </Link>
        <Link className="gx-btn gx-outline" to={profilePath(guest)}>
          Details
        </Link>
      </div>
    </article>
  );
}

export function GuestRegistry({ dir }) {
  const { rows, shown, picked } = dir;
  const list = useRef(null);
  // On a narrow screen the document opens over the list, but only when asked for.
  const [open, setOpen] = useState(false);

  // The guest on show stays in view: after a search, a new page, a new guest, or coming back from a profile.
  useEffect(() => {
    const box = list.current;
    const row = box?.querySelector(".gs-entry.is-on")?.parentElement;
    if (!row) return;
    const inView = row.offsetTop >= box.scrollTop && row.offsetTop + row.offsetHeight <= box.scrollTop + box.clientHeight;
    if (!inView) box.scrollTop = row.offsetTop - (box.clientHeight - row.offsetHeight) / 2;
  }, [shown?.customerId, rows?.length, dir.addedId]);

  return (
    <>
      <Toolbar dir={dir} />
      {dir.error || !rows ? (
        <DataState data={{ rows: null, error: dir.error, reload: dir.reload }} what="guests" lines={7} />
      ) : !rows.length && !dir.offset ? (
        <Empty
          icon={UsersRound}
          title={dir.searched ? "No guest matches that. Check the spelling, or add a new guest." : "No guests yet. Add the first one."}
        >
          {dir.searched && (
            <button type="button" className="gx-btn gx-outline" onClick={() => dir.setSearch("")}>
              Clear search
            </button>
          )}
        </Empty>
      ) : (
        <div className={"gs-desk" + (dir.loading ? " is-busy" : "")} aria-busy={dir.loading}>
          <section className="gs-directory" aria-labelledby="gs-directory-title">
            <h2 id="gs-directory-title">Guest directory</h2>
            <ul ref={list} className="gs-list fd-scroll" onKeyDown={pickWithArrows}>
              {rows.map((g) => (
                <Entry
                  key={g.customerId}
                  guest={g}
                  on={g === shown}
                  isNew={g.customerId === dir.addedId}
                  onPick={() => {
                    dir.pick(g.customerId);
                    setOpen(window.matchMedia("(max-width: 1100px)").matches);
                  }}
                />
              ))}
            </ul>
            <Pagination dir={dir} />
          </section>
          {shown && (
            <DetailPane open={open && Boolean(picked)} name="Selected guest" stamp={shown.customerId} onClose={() => setOpen(false)}>
              <IdentityDocument guest={shown} />
            </DetailPane>
          )}
          <Connector stamp={`${shown?.customerId}/${dir.offset}/${rows.length}`} />
        </div>
      )}
    </>
  );
}
