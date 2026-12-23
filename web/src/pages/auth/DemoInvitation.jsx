import { Clock3, UserRound, UsersRound } from "lucide-react";
import { Crest } from "../../components/brand/Crest.jsx";

/** The invitation card beside the form: a way in for people without an account. */
export function DemoInvitation({ demo, busy, ready }) {
  const action = (role, text, Icon, style) => (
    <button type="button" className={style} disabled={busy || !ready} onClick={() => demo.launch(role)}>
      {demo.opening === role ? <span className="gk-spin" aria-hidden="true" /> : <Icon size={18} aria-hidden="true" />}
      {demo.opening === role ? "Opening your demo" : text}
    </button>
  );
  return (
    <aside className="gk-invite" aria-labelledby="demo-heading">
      <span className="gk-seal" aria-hidden="true">
        <Crest size={46} />
      </span>
      <h2 id="demo-heading">Try the demo hotel</h2>
      <p>Sample rooms, guests and bills in a hotel of your own. No password needed.</p>
      <div className="gk-invite-actions">
        {action("STAFF", "Demo as staff", UsersRound, "ga-solid")}
        {action("ADMIN", "Demo as admin", UserRound, "ga-line")}
      </div>
      {demo.error && (
        <p className="gk-alert" role="alert">
          {demo.error}
        </p>
      )}
      <p className="gk-invite-foot">
        <Clock3 size={15} aria-hidden="true" /> Deleted after two hours
      </p>
    </aside>
  );
}
