import { Mail, MapPin, Phone } from "lucide-react";

const firstLetter = (word) =>
  typeof Intl.Segmenter === "function" ? [...new Intl.Segmenter().segment(word)][0].segment : Array.from(word)[0];

/** First letters of the first and last name. */
export function initialsOf(name) {
  const words = String(name || "").replace(/[^\p{L}\p{M}\p{N}\s]/gu, "").trim().split(/\s+/).filter(Boolean);
  const ends = words.length > 1 ? [words[0], words.at(-1)] : words;
  return ends.map(firstLetter).join("").toLocaleUpperCase() || "?";
}

const octagon = (turn) =>
  Array.from({ length: 8 }, (_, i) => {
    const a = ((i * 45 + turn) * Math.PI) / 180;
    return `${(50 + 46 * Math.cos(a)).toFixed(2)},${(50 + 46 * Math.sin(a)).toFixed(2)}`;
  }).join(" ");
const FRAME = [octagon(0), octagon(22.5)];

/** A guest's initials in the hotel's interlaced gold frame. */
export function GuestMonogram({ name, size = "s" }) {
  return (
    <span className={"gs-mono is-" + size} aria-hidden="true">
      <svg viewBox="0 0 100 100" fill="none" stroke="currentColor">
        <circle cx="50" cy="50" r="48" />
        {FRAME.map((points) => (
          <polygon key={points} points={points} />
        ))}
        <circle cx="50" cy="50" r="38" />
      </svg>
      <b>{initialsOf(name)}</b>
    </span>
  );
}

/** Stepped gold lines for the corner of a document. */
export function CornerMotif({ side = "right" }) {
  return (
    <svg className={"gs-corner is-" + side} viewBox="0 0 124 124" fill="none" stroke="currentColor" aria-hidden="true">
      <path d="M1.500 1.500h15v15h-15zM16.500 4.500H122M16.500 9.500H84M4.500 16.500V122M9.500 16.500V84" />
      <path d="M58 14.500H25.500v11h-11V58M25.500 14.500h-9v2M14.500 25.500v-9" />
    </svg>
  );
}

/** Phone, email and address. Anything the hotel does not have is said plainly. */
export function GuestContact({ guest }) {
  return (
    <dl className="gs-contact">
      {[
        [Phone, "Phone", guest.phone, "tel:" + String(guest.phone).replace(/[^\d+]/g, "")],
        [Mail, "Email", guest.email, "mailto:" + guest.email],
        [MapPin, "Address", guest.address],
      ].map(([Icon, name, value, href]) => (
        <div key={name}>
          <Icon size={19} strokeWidth={1.7} aria-hidden="true" />
          <dt>{name}</dt>
          <dd className={value ? undefined : "is-none"}>{value ? href ? <a href={href}>{value}</a> : value : "Not given"}</dd>
        </div>
      ))}
    </dl>
  );
}

export const bookRoomPath = (guest) => "/staff/front-desk?new=1&guest=" + guest.customerId;
export const profilePath = (guest) => "/staff/guests?guest=" + guest.customerId;
