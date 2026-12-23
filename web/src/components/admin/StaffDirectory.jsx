import { useEffect, useState } from "react";
import { Copy, Dices, KeyRound, PencilLine, Power, RefreshCw, Search, UserPlus, UsersRound } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { useMutation } from "../../hooks/useMutation.js";
import { useRecords } from "../../hooks/useStaffRecords.js";
import { Dialog } from "../ui/Dialog.jsx";
import { ConfirmDialog, Feedback, Field } from "../staff/WorkspaceUI.jsx";
import { StatusChip } from "../workspace/Panel.jsx";
import { DetailPane, Empty, Facts, Paper, pickWithArrows } from "../frontdesk/parts.jsx";
import { GuestMonogram } from "../guests/parts.jsx";
import { StatusSummary, useDrawer } from "../rooms/parts.jsx";
import { Problem, Skeleton } from "../billing/parts.jsx";

const PAGE = 50;
const roleName = (s) => (s.role === "ADMIN" ? "Administrator" : "Staff");

function StaffChips({ person }) {
  return (
    <span className="fd-chips">
      <StatusChip tone={person.active ? "good" : "plain"}>{person.active ? "Can sign in" : "Switched off"}</StatusChip>
      {person.mustChangePassword && <StatusChip tone="warn">New password not chosen</StatusChip>}
    </span>
  );
}

// Without letters and digits that look alike, because these are read out or copied by hand.
const LETTERS = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";

/** 16 random characters in groups of four. */
export function randomPassword() {
  const out = [];
  while (out.length < 16) {
    // Numbers past the last full round are thrown away, so every character is equally likely.
    for (const n of crypto.getRandomValues(new Uint8Array(32))) if (n < 256 - (256 % LETTERS.length) && out.length < 16) out.push(LETTERS[n % LETTERS.length]);
  }
  return out.join("").replace(/(.{4})(?=.)/g, "$1-");
}

const passwordProblem = (p) =>
  [...p].length < 12 ? "Use at least 12 characters." : new TextEncoder().encode(p).length > 72 ? "This password is too long." : new Set(p).size < 5 ? "Too easy to guess. Mix in more characters." : "";

function PasswordField() {
  const [value, setValue] = useState("");
  return (
    <>
      <Field title="Temporary password">
        <span className="ad-password">
          <input
            name="temporaryPassword"
            required
            maxLength={72}
            autoComplete="off"
            autoCapitalize="none"
            spellCheck={false}
            value={value}
            ref={(el) => el?.setCustomValidity(passwordProblem(value))}
            onChange={(e) => setValue(e.target.value)}
          />
          <button type="button" className="gx-btn gx-outline is-small" onClick={() => setValue(randomPassword())}>
            <Dices size={16} aria-hidden="true" /> Make one
          </button>
        </span>
      </Field>
      <p className="pms-note">Type at least 12 characters or let us make one. They choose their own password when they first sign in.</p>
    </>
  );
}

/** Shown once, right after a password was given. It isn't stored anywhere and can't be looked up again. */
function Handover({ card, hotelId, isDemo, onClose }) {
  const [copied, setCopied] = useState("");
  const rows = [
    ["Hotel ID", hotelId],
    ["Staff ID", card.username],
    ["Temporary password", card.password],
  ].filter(([, v]) => v);
  async function copy() {
    try {
      await navigator.clipboard.writeText(rows.map((r) => r.join(": ")).join("\n"));
      setCopied("Copied.");
    } catch {
      setCopied("Your browser didn't allow copying. Write it down instead.");
    }
  }
  return (
    <Dialog variant="sheet" title={`Give this to ${card.fullName}`} note="The password is shown only now." onClose={onClose}>
      <dl className="ad-handover">
        {rows.map(([name, value]) => (
          <div key={name}>
            <dt>{name}</dt>
            <dd>{value}</dd>
          </div>
        ))}
      </dl>
      <p className="pms-note">
        {isDemo
          ? "This account is part of your demo. It can't be used to sign in and is deleted with the demo."
          : "They sign in on the Staff page and then choose their own password. If this one gets lost, reset it to make another."}
      </p>
      <div className="ga-actions">
        <button type="button" className="gx-btn gx-gold" onClick={onClose}>
          I've passed it on
        </button>
        <button type="button" className="gx-btn gx-outline" onClick={copy}>
          <Copy size={16} aria-hidden="true" /> Copy
        </button>
      </div>
      <p role="status" className="pms-note">
        {copied}
      </p>
    </Dialog>
  );
}

/** Adds someone, changes their details, or gives them a new temporary password. */
function StaffForm({ form, m, onSave, onClose }) {
  const { mode, person } = form;
  const words = {
    create: ["Add staff", "Add staff"],
    edit: ["Edit staff", "Save changes"],
    reset: ["Reset password", "Reset password"],
  }[mode];
  return (
    <Dialog variant="sheet" title={words[0]} note={person && `${person.fullName}, @${person.username}`} busy={m.busy} onClose={onClose}>
      <form
        onSubmit={(e) => {
          e.preventDefault();
          const f = new FormData(e.currentTarget);
          const text = (k) => String(f.get(k) || "").trim();
          const password = f.get("temporaryPassword");
          const details = { fullName: text("fullName"), email: text("email") || null, phone: text("phone") || null, department: text("department") || null };
          onSave(mode === "reset" ? { temporaryPassword: password } : mode === "create" ? { ...details, username: text("username"), active: f.get("active") === "on", temporaryPassword: password } : details);
        }}
      >
        <Feedback m={{ error: m.error }} />
        {mode === "create" && (
          <Field title="Staff ID">
            <input name="username" required minLength={3} maxLength={80} pattern="[A-Za-z0-9_.\-]{3,80}" title="Letters, numbers, dots, dashes and underscores" autoComplete="off" />
          </Field>
        )}
        {mode !== "reset" && (
          <>
            <Field title="Full name">
              <input name="fullName" required maxLength={120} pattern=".*\S.*" title="Enter their name" defaultValue={person?.fullName || ""} />
            </Field>
            <Field title="Department (optional)">
              <input name="department" maxLength={60} list="ad-departments" autoComplete="off" defaultValue={person?.department || ""} />
            </Field>
            <datalist id="ad-departments">
              {["Front office", "Housekeeping", "Accounts", "Maintenance", "Restaurant"].map((d) => (
                <option key={d} value={d} />
              ))}
            </datalist>
            <Field title="Email (optional)">
              <input name="email" type="email" maxLength={254} defaultValue={person?.email || ""} />
            </Field>
            <Field title="Phone (optional)">
              <input name="phone" type="tel" maxLength={32} placeholder="+91" defaultValue={person?.phone || ""} />
            </Field>
          </>
        )}
        {mode !== "edit" && <PasswordField />}
        {mode === "create" && (
          <label className="ad-check">
            <input type="checkbox" name="active" defaultChecked /> Can sign in straight away
          </label>
        )}
        <div className="ga-actions">
          <button className="gx-btn gx-gold" disabled={m.busy}>
            {m.busy ? "Saving…" : words[1]}
          </button>
          <button type="button" className="gx-btn gx-outline" disabled={m.busy} onClick={onClose}>
            Cancel
          </button>
        </div>
      </form>
    </Dialog>
  );
}

/** Everyone who can sign in, and one person's card beside the list. */
export function StaffDirectory() {
  const { account, isDemo } = useSession();
  const m = useMutation();
  const drawer = useDrawer();
  const [query, setQuery] = useState("");
  const [state, setState] = useState("");
  const [card, setCard] = useState(null);
  // Up to one page is searched right here. A longer list is searched by the server.
  const [path, setPath] = useState("/staff");
  const [long, setLong] = useState(false);
  const data = useRecords(path);
  const [picked, setPicked] = useState(null);
  const [form, setForm] = useState(null);
  const [ask, setAsk] = useState(null);
  const [done, setDone] = useState("");

  const all = data.rows || [];
  const q = query.trim().toLowerCase();
  const { setOffset } = data;
  useEffect(() => {
    if (all.length === PAGE) setLong(true);
  }, [all.length]);
  useEffect(() => {
    if (!long) return;
    const t = setTimeout(() => {
      setPath(`/staff?q=${encodeURIComponent(q)}` + (state ? `&active=${state === "on"}` : ""));
      setOffset(0);
    }, 300);
    return () => clearTimeout(t);
  }, [long, q, state]);
  const rows = all.filter(
    (s) => (!state || s.active === (state === "on")) && [s.fullName, s.username, s.email, s.phone, s.department].filter(Boolean).join(" ").toLowerCase().includes(q)
  );
  const shown = rows.find((s) => s.staffId === picked) || rows[0];
  const count = (on) => (data.rows ? all.filter((s) => s.active === on).length : undefined);
  const partial = long;

  async function save(path, method, body, text) {
    setDone("");
    const saved = await m.run(path, { method, body });
    if (saved) {
      setForm(null);
      setDone(text);
      if (body.temporaryPassword) setCard({ fullName: saved.fullName, username: saved.username, password: body.temporaryPassword });
      data.reload();
    }
    setAsk(null);
  }
  const begin = (next) => {
    m.clear();
    setDone("");
    setForm(next);
  };

  return (
    <div className="fd rm gs ad">
      <div className="fd-bar ad-titlebar">
        <h1>Staff accounts</h1>
        <div className="fd-bar-end">
          <button type="button" className="gx-link fd-refresh" onClick={data.reload}>
            <RefreshCw size={16} aria-hidden="true" /> Refresh
          </button>
          <button type="button" className="gx-btn gx-gold is-small" onClick={() => begin({ mode: "create" })}>
            <UserPlus size={17} aria-hidden="true" /> Add staff
          </button>
        </div>
      </div>
      {account.hotelId && (
        <p className="ad-lead">
          Hotel ID <strong className="ad-code">{account.hotelId}</strong> Staff sign in with this, their staff ID and their password.
        </p>
      )}
      {!form && <Feedback m={{ error: m.error, message: done }} />}
      <StatusSummary
        name="Filter staff"
        value={state}
        onChange={setState}
        partial={partial}
        items={[
          { key: "", title: "Everyone", count: data.rows?.length },
          { key: "on", title: "Can sign in", count: count(true), tone: "good" },
          { key: "off", title: "Switched off", count: count(false), tone: "plain" },
        ]}
      />
      {data.error && <Problem onRetry={data.reload}>{data.error}</Problem>}
      {!data.rows && !data.error && !long && <Skeleton what="staff" />}
      {(data.rows || long) && (
        <div className="fd-split">
          <section className="ad-people" aria-label="Staff">
            <label className="fd-filter is-wide">
              <Search size={17} aria-hidden="true" />
              <input type="search" value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Name, staff ID or department" aria-label="Find someone" />
            </label>
            {!data.rows && !data.error && <Skeleton what="staff" />}
            {data.rows && !shown && <Empty icon={UsersRound} title="Nobody matches." />}
            {data.rows && !partial && !q && !state && all.length < 2 && (
              <Empty icon={UserPlus} title="No staff yet. Add the first person so they can sign in." />
            )}
            <ul onKeyDown={pickWithArrows}>
              {rows.map((s) => (
                <li key={s.staffId}>
                  <button
                    type="button"
                    data-pick={s.staffId}
                    className={"gs-entry" + (s === shown ? " is-on" : "") + (s.active ? "" : " is-off")}
                    aria-pressed={s === shown}
                    onClick={() => {
                      setPicked(s.staffId);
                      drawer.show();
                    }}
                  >
                    <GuestMonogram name={s.fullName} />
                    <span className="gs-entry-text">
                      <strong>{s.fullName}</strong>
                      <span>
                        @{s.username}, {s.department || roleName(s).toLowerCase()}
                      </span>
                    </span>
                    <StaffChips person={s} />
                  </button>
                </li>
              ))}
            </ul>
            {(data.offset > 0 || all.length === PAGE) && (
              <div className="ad-turn">
                <button type="button" className="gx-btn gx-outline is-small" disabled={!data.offset} onClick={() => data.setOffset((n) => n - PAGE)}>
                  Previous
                </button>
                <button type="button" className="gx-btn gx-outline is-small" disabled={all.length < PAGE} onClick={() => data.setOffset((n) => n + PAGE)}>
                  Next
                </button>
              </div>
            )}
          </section>
          {shown && (
            <DetailPane open={drawer.open} name="Selected person" stamp={shown.staffId} onClose={drawer.close}>
              <Paper title={shown.fullName} reference={"@" + shown.username} note={roleName(shown)}>
                <StaffChips person={shown} />
                <Facts
                  rows={[
                    ["Staff ID", shown.username],
                    ["Department", shown.department || "Not given"],
                    ["Email", shown.email || "Not given"],
                    ["Phone", shown.phone || "Not given"],
                  ]}
                />
                {shown.role === "STAFF" ? (
                  <div className="ad-person-actions">
                    <button type="button" className="gx-btn gx-gold" disabled={m.busy} onClick={() => begin({ mode: "edit", person: shown })}>
                      <PencilLine size={16} aria-hidden="true" /> Edit details
                    </button>
                    <button type="button" className="gx-btn gx-outline" disabled={m.busy} onClick={() => begin({ mode: "reset", person: shown })}>
                      <KeyRound size={16} aria-hidden="true" /> Reset password
                    </button>
                    <button
                      type="button"
                      className={"gx-link" + (shown.active ? " is-danger" : "")}
                      disabled={m.busy}
                      onClick={() => {
                        m.clear();
                        setDone("");
                        setAsk(shown);
                      }}
                    >
                      <Power size={16} aria-hidden="true" /> {shown.active ? "Switch off this account" : "Let them sign in again"}
                    </button>
                  </div>
                ) : (
                  <p className="rm-note">Administrator accounts can't be changed here.</p>
                )}
              </Paper>
            </DetailPane>
          )}
        </div>
      )}
      <div className="fd-dialogs">
        {card && <Handover card={card} hotelId={account.hotelId} isDemo={isDemo} onClose={() => setCard(null)} />}
        {form && (
          <StaffForm
            form={form}
            m={m}
            onClose={() => setForm(null)}
            onSave={(body) =>
              form.mode === "create"
                ? save("/staff", "POST", body, `${body.fullName}'s account is ready.`)
                : form.mode === "edit"
                  ? save("/staff/" + form.person.staffId, "PUT", body, `${body.fullName}'s details are changed.`)
                  : save(`/staff/${form.person.staffId}/reset-password`, "POST", body, `${form.person.fullName} has a new temporary password.`)
            }
          />
        )}
        <ConfirmDialog
          dialog={
            ask && {
              title: ask.active ? `Switch off ${ask.fullName}'s account?` : `Let ${ask.fullName} sign in again?`,
              message: ask.active ? "They are signed out straight away and can't sign in until you switch it back on." : "They will be able to use the hotel system again.",
              confirmLabel: ask.active ? "Switch off" : "Switch on",
              danger: ask.active,
            }
          }
          busy={m.busy}
          onCancel={() => setAsk(null)}
          onConfirm={() => save(`/staff/${ask.staffId}/active`, "PUT", { active: !ask.active }, `${ask.fullName}'s account is ${ask.active ? "switched off" : "switched on"}.`)}
        />
      </div>
    </div>
  );
}
