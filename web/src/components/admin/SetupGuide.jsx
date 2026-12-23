import { Link } from "react-router-dom";
import { Check } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { useKeyed } from "../../hooks/useBilling.js";
import { Panel } from "../workspace/Panel.jsx";

const finishedKey = (hotelId) => "ga-setup-done-" + hotelId;
function wasFinished(hotelId) {
  try {
    return localStorage.getItem(finishedKey(hotelId)) === "1";
  } catch {
    return false;
  }
}

/** What a new hotel still needs before its first guest. Read from the hotel's own records; gone once all of it is there. */
export function SetupGuide() {
  const { call, account } = useSession();
  const { hotelId } = account;
  const { data } = useKeyed(hotelId && !wasFinished(hotelId) ? "setup" + hotelId : "", async (signal) => {
    const [settings, rooms, staff, bookings] = await Promise.all(["/operations/settings", "/rooms?limit=1", "/staff?limit=2", "/bookings?limit=1"].map((path) => call(path, { signal })));
    const done = [settings.some((s) => s.setting_key === "room_tax_pct" && s.setting_value), rooms.length > 0, staff.length > 1, bookings.length > 0];
    if (done.every(Boolean)) {
      try {
        localStorage.setItem(finishedKey(hotelId), "1");
      } catch {
        // Then it is simply looked up again next time.
      }
    }
    return done;
  });
  if (!data || data.every(Boolean)) return null;

  const steps = [
    ["Check hotel details and set the room tax", "Bills can't be opened without it.", "/staff/settings", "Hotel details"],
    ["Add your rooms", "Give each one a number, type, floor and nightly price.", "/staff/rooms", "Add rooms"],
    ["Create staff accounts", `They sign in with your hotel ID, ${hotelId}.`, "/staff/employees", "Add staff"],
    ["Make the first booking", "Then check the guest in from the front desk.", "/staff/front-desk?new=1", "New booking"],
  ];
  const next = data.indexOf(false);
  return (
    <Panel id="setup-title" title="Set up your hotel" className="ad-setup" aside={<span>{data.filter(Boolean).length} of 4 done</span>}>
      <ol>
        {steps.map(([title, text, to, action], i) => (
          <li key={to} className={data[i] ? "is-done" : ""}>
            <i aria-hidden="true">{data[i] ? <Check size={16} /> : i + 1}</i>
            <div>
              <strong>{title}</strong>
              <span>{data[i] ? "Done" : text}</span>
            </div>
            {!data[i] && (
              <Link className={"gx-btn is-small " + (i === next ? "gx-gold" : "gx-outline")} to={to}>
                {action}
              </Link>
            )}
          </li>
        ))}
      </ol>
    </Panel>
  );
}
