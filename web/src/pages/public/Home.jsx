import { Link } from "react-router-dom";
import { motion } from "motion/react";
import {
  ArrowDown,
  BedDouble,
  CalendarPlus,
  ConciergeBell,
  DoorOpen,
  FileText,
  IndianRupee,
  Monitor,
  UserRound,
  UsersRound,
} from "lucide-react";
import { BackendStatusIndicator } from "../../components/ui/BackendStatusIndicator.jsx";
import { useBackendReadiness } from "../../context/BackendReadinessContext.jsx";
import { useDemoLaunch } from "../../hooks/useDemoLaunch.js";
import { useNight } from "../../hooks/useNight.js";
import "./home.css";

/** Comes in gently the first time it's scrolled to. */
function Reveal({ delay = 0, ...props }) {
  return (
    <motion.div
      initial={{ opacity: 0, y: 14 }}
      whileInView={{ opacity: 1, y: 0 }}
      viewport={{ once: true, amount: 0.25 }}
      transition={{ duration: 0.5, delay, ease: "easeOut" }}
      {...props}
    />
  );
}

/** The same picture saved at several widths, so the browser never has to stretch or heavily shrink one. */
const sharp = (name, full, smaller) => ({
  src: `/landing/${name}.webp`,
  srcSet: [...smaller.map((w) => `/landing/${name}-${w}.webp ${w}w`), `/landing/${name}.webp ${full}w`].join(", "),
});

function SectionHead({ title, children }) {
  return (
    <div className="lp-head">
      <h2>{title}</h2>
      {children && <p>{children}</p>}
    </div>
  );
}

// `at` is where each line meets the picture of the building.
const PARTS = [
  { side: "left", at: "mid", name: "Housekeeping", text: "Cleaning tasks for each room, who has them and how urgent they are." },
  { side: "left", at: "low", name: "Reception", text: "Take a booking, check guests in and out, move a stay to other dates." },
  { side: "right", at: "top", name: "Guest rooms", text: "Which rooms are free, occupied or waiting to be cleaned." },
  { side: "right", at: "mid", name: "Repairs", text: "Take a room out of use until the problem is fixed." },
  { side: "right", at: "low", name: "Billing", text: "Room, extras and tax on one bill, settled at check-out." },
];

function Rows({ head, rows, end }) {
  return (
    <table className={end ? "lp-rows ends-right" : "lp-rows"}>
      <thead>
        <tr>
          {head.map((h) => (
            <th key={h} scope="col">
              {h}
            </th>
          ))}
        </tr>
      </thead>
      <tbody>
        {rows.map((r) => (
          <tr key={r[0]}>
            {r.map((c, i) => (
              <td key={i}>{c}</td>
            ))}
          </tr>
        ))}
      </tbody>
    </table>
  );
}

const Dot = ({ is, children }) => (
  <span className="lp-dot">
    <i className={"is-" + is} aria-hidden="true" />
    {children}
  </span>
);

const FEATURES = [
  {
    title: "Front desk and bookings",
    image: "front-desk",
    alt: "The reception desk: a navy counter with a marble top in front of a panelled wall.",
    panel: (
      <Rows
        head={["Arriving", "Room", "Nights"]}
        rows={[
          ["Harpreet Gill", "107", "2"],
          ["Joseph Mathew", "206", "1"],
          ["Ananya Sen", "104", "2"],
        ]}
      />
    ),
  },
  {
    title: "Guest records",
    image: "guest-card",
    alt: "A guest registration card on a marble counter, with a pen, a brass bell and the key to room 204.",
    panel: (
      <div className="lp-guest">
        <p>
          <span aria-hidden="true">MK</span>
          <b>Meera Krishnan</b>
          <small>+91 98450 11230</small>
        </p>
        <ul>
          <li>Contact details</li>
          <li>Past stays</li>
          <li>Bookings ahead</li>
          <li>Unpaid bills</li>
        </ul>
      </div>
    ),
  },
  {
    title: "Rooms and housekeeping",
    image: "room-ready",
    alt: "A made bed in morning light with folded towels and a room key on top.",
    panel: (
      <Rows
        head={["Room", "Now", "Next"]}
        rows={[
          ["204", <Dot is="free">Free</Dot>, "Ready for a guest"],
          ["206", <Dot is="cleaning">Cleaning</Dot>, "Arrival today"],
          ["106", <Dot is="repair">Under repair</Dot>, "Tap leaking"],
        ]}
      />
    ),
  },
  {
    title: "Billing and payments",
    image: "bill",
    alt: "A printed Grand Azure invoice on a desk with a pen, a key and a bell.",
    panel: (
      <Rows
        end
        head={["Bill for room 102", "With tax"]}
        rows={[
          ["Room, 2 nights", "₹6,272"],
          ["Laundry", "₹531"],
          ["Paid by UPI", "₹3,000"],
        ]}
      />
    ),
  },
  {
    title: "Past stays and invoices",
    image: "records",
    alt: "A corridor lined with shelves of bound hotel ledgers.",
    panel: (
      <Rows
        end
        head={["Invoice", "Guest", "Total"]}
        rows={[
          ["GA-00000042", "Arjun Nair", "₹10,080"],
          ["GA-00000041", "Kavya Iyer", "₹9,408"],
          ["GA-00000040", "Imran Qureshi", "₹15,120"],
        ]}
      />
    ),
  },
  {
    title: "Reports and administration",
    image: "office",
    alt: "The manager's office, with a wooden desk, bookshelves and a tall window.",
    panel: (
      <ul className="lp-admin">
        <li>
          <b>Occupancy</b> by day and month
        </li>
        <li>
          <b>Room prices</b> and seasonal rules
        </li>
        <li>
          <b>Daily closing</b> of the money
        </li>
        <li>
          <b>Staff accounts</b> and activity log
        </li>
      </ul>
    ),
  },
];

const STEPS = [
  [CalendarPlus, "Booking", "Choose the guest, dates and a free room"],
  [ConciergeBell, "Check-in", "The room turns to occupied"],
  [BedDouble, "Stay", "Note requests and repairs by room"],
  [IndianRupee, "Charges", "Add laundry, meals and transport"],
  [DoorOpen, "Check-out", "Settle the bill; cleaning is next"],
  [FileText, "Invoice", "Print it, save it, find it later"],
];

const NOTES = [
  { at: "a", name: "Arriving and leaving", text: "Check guests in or open their bill from here." },
  { at: "b", name: "The day in numbers", text: "Arrivals, departures and free rooms, counted for you." },
  { at: "c", name: "Every room as a key", text: "Blue is occupied, green is free, amber is being cleaned." },
];

export default function Home() {
  const night = useNight();
  const light = night ? "night" : "day";
  const { isReady } = useBackendReadiness();
  const demo = useDemoLaunch();
  const demoButton = (role, text, Icon, style) => (
    <button
      type="button"
      className={"ga-btn " + style}
      disabled={Boolean(demo.opening) || !isReady}
      onClick={() => demo.launch(role)}
    >
      {demo.opening === role ? <span className="gk-spin" aria-hidden="true" /> : <Icon size={18} aria-hidden="true" />}
      {demo.opening === role ? "Opening your demo" : text}
    </button>
  );

  return (
    <div className="lp">
      <section className="lp-hero" aria-labelledby="lp-title">
        <picture key={light}>
          <source media="(max-width: 560px)" srcSet={`/landing/lobby-${light}-tall.webp`} />
          <img
            {...sharp(`lobby-${light}`, 1920, [1200])}
            sizes="(max-aspect-ratio: 16/9) 178vh, 100vw"
            width="1920"
            height="1080"
            alt="The hotel lobby: stone arches, navy reception desks on both sides and a marble floor."
            fetchPriority="high"
          />
        </picture>
        <div className="lp-hero-copy">
          <p className="lp-eyebrow">For hotel staff and managers</p>
          <h1 id="lp-title">
            Every guest, every room. <span>One front desk.</span>
          </h1>
          <p>Bookings, check-in, housekeeping and bills, kept together and up to date.</p>
          <div className="lp-actions">
            <a className="ga-btn ga-gold" href="#demo">
              Explore the demo
            </a>
            <a className="ga-btn ga-ivory" href="#features">
              See what it does
            </a>
          </div>
        </div>
        <a className="lp-scroll" href="#overview">
          Scroll to explore <ArrowDown size={18} aria-hidden="true" />
        </a>
      </section>

      <section className="lp-ivory" id="overview">
        <div className="site-width">
          <SectionHead title="The whole hotel, floor by floor">
            Each part of the building has its own screen, and they all share the same records.
          </SectionHead>
          <div className="lp-building">
            <img
              {...sharp("building", 2400, [600, 900])}
              sizes="(max-width: 640px) 92vw, 590px"
              width="2400"
              height="2400"
              loading="lazy"
              alt="A model of the hotel with its front walls removed, showing guest rooms, a linen room, reception, an office and the billing desk."
            />
            {PARTS.map(({ side, at, name, text }, i) => (
              <Reveal key={name} className={`lp-part on-${side} at-${at}`} delay={i * 0.08}>
                <h3>{name}</h3>
                <p>{text}</p>
              </Reveal>
            ))}
          </div>
        </div>
      </section>

      <section className="lp-white" id="features">
        <div className="site-width">
          <SectionHead title="What the hotel does all day">The names and amounts here are sample records.</SectionHead>
          <div className="lp-features">
            {FEATURES.map(({ title, image, alt, panel }) => (
              <article key={title}>
                <img
                  {...sharp(image, ["bill", "room-ready"].includes(image) ? 2000 : 1280, [400, 720])}
                  sizes="(min-width: 1181px) 262px, (min-width: 761px) 46vw, 92vw"
                  width="1280"
                  height="960"
                  loading="lazy"
                  alt={alt}
                />
                <div>
                  <h3>{title}</h3>
                  <div className="lp-panel">{panel}</div>
                </div>
              </article>
            ))}
          </div>
        </div>
      </section>

      <section className="lp-ivory" id="how">
        <div className="site-width">
          <SectionHead title="From arrival to departure">One stay, and what happens to it in the system.</SectionHead>
          <ol className="lp-steps">
            {STEPS.map(([Icon, name, text], i) => (
              <li key={name}>
                <span aria-hidden="true">
                  <Icon size={22} />
                </span>
                <h3>
                  {i + 1}. {name}
                </h3>
                <p>{text}</p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      <section className="lp-white lp-screens" id="screens">
        <div className="site-width">
          <SectionHead title="The first screen of the day">
            This is the real Today screen, with sample guests. It opens when you sign in.
          </SectionHead>
          <div className="lp-app">
            <img
              {...sharp(`app-today-${night ? "dark" : "light"}`, 2160, [900, 1350])}
              sizes="(max-width: 560px) 130vw, (max-width: 960px) 94vw, 900px"
              width="2160"
              height="1350"
              loading="lazy"
              alt="The Today screen: four arrivals, two departures, the number of free rooms and a board of room keys."
            />
            {NOTES.map(({ at, name, text }, i) => (
              <Reveal key={name} className={`lp-note note-${at}`} delay={i * 0.1}>
                <h3>{name}</h3>
                <p>{text}</p>
              </Reveal>
            ))}
          </div>
        </div>
      </section>

      <section className="lp-ivory" id="workspaces">
        <div className="site-width">
          <SectionHead title="One hotel, two ways in">
            Staff see what they need for the day. Money rules and accounts are for administrators. New here?{" "}
            <Link to="/signup">Create an admin account</Link> and set up your own hotel.
          </SectionHead>
          <div className="lp-doors">
            <article>
              <img
                {...sharp("staff-desk", 1280, [400, 720])}
                sizes="(min-width: 1061px) 360px, (min-width: 561px) 46vw, 92vw"
                width="1280"
                height="960"
                loading="lazy"
                alt="Behind the reception desk: the Today screen, a lamp, a bell and the key rack."
              />
              <div>
                <h3>Staff</h3>
                <p>Bookings, check-in and check-out, guests, rooms, cleaning tasks, charges and payments.</p>
                <Link className="ga-btn ga-gold" to="/staff/login">
                  Staff sign in
                </Link>
              </div>
            </article>
            <article className="is-admin">
              <img
                {...sharp("meeting-room", 1280, [400, 720])}
                sizes="(min-width: 1061px) 360px, (min-width: 561px) 46vw, 92vw"
                width="1280"
                height="960"
                loading="lazy"
                alt="A meeting room with a long wooden table and navy chairs."
              />
              <div>
                <h3>Administrator</h3>
                <p>Everything staff can do, plus prices, discounts, refunds, reports, staff accounts and the activity log.</p>
                <Link className="ga-btn ga-gold" to="/admin/login">
                  Admin sign in
                </Link>
              </div>
            </article>
          </div>
        </div>
      </section>

      <section className="lp-white" id="devices">
        <div className="site-width">
          <SectionHead title="In the browser or on the desktop" />
          <figure className="lp-devices">
            <img
              {...sharp("devices", 1800, [900, 1350])}
              sizes="(max-width: 960px) 94vw, 900px"
              width="1800"
              height="1000"
              loading="lazy"
              alt="A desk with a monitor showing the Today screen and a laptop showing the list of rooms."
            />
            <figcaption>
              <span>
                <Monitor size={18} aria-hidden="true" /> A web page for any computer, tablet or phone, and a desktop
                app. Both work on the same hotel records.
              </span>
            </figcaption>
          </figure>
        </div>
      </section>

      <section className="lp-white lp-demo-wrap" id="demo">
        <div className="site-width">
          <div className="lp-demo">
            <h2>Step inside Grand Azure</h2>
            <p>Open a small hotel with sample guests and bookings, and use it as staff or as the administrator.</p>
            <div className="lp-actions">
              {demoButton("STAFF", "Explore as staff", UsersRound, "ga-ghost")}
              {demoButton("ADMIN", "Explore as admin", UserRound, "ga-gold")}
            </div>
            <BackendStatusIndicator />
            {demo.error && (
              <p className="gk-alert" role="alert">
                {demo.error}
              </p>
            )}
            <small>No password needed. Your demo hotel is separate from the real one and is deleted after two hours.</small>
          </div>
        </div>
      </section>
    </div>
  );
}
