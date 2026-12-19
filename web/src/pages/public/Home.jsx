import { Link } from "react-router-dom";
import { motion, useReducedMotion } from "motion/react";
import { ArrowRight } from "lucide-react";
import { BackendStatusIndicator } from "../../components/ui/BackendStatusIndicator.jsx";
import "./home.css";

function EditorialPhoto({ name, alt, priority = false, className = "" }) {
  const isHero = name === "pms-hero-3d";
  return (
    <figure className={`ga-lp-photo ${className}`.trim()}>
      <img
        src={`/landing/${name}.webp`}
        alt={alt}
        srcSet={
          isHero
            ? "/landing/pms-hero-3d-800.webp 800w, /landing/pms-hero-3d.webp 1210w"
            : undefined
        }
        sizes={
          isHero
            ? "(max-width: 900px) calc(100vw - 36px), 46vw"
            : "(max-width: 900px) calc(100vw - 36px), 40vw"
        }
        loading={priority ? "eager" : "lazy"}
        fetchPriority={priority ? "high" : undefined}
        decoding="async"
      />
    </figure>
  );
}

export default function Home() {
  const reduced = useReducedMotion();
  const enter = reduced
    ? {}
    : {
        initial: { opacity: 0, y: 8 },
        animate: { opacity: 1, y: 0 },
        transition: { duration: 0.42, ease: "easeOut" },
      };

  return (
    <div className="ga-lp">
      <section className="ga-lp-hero" id="overview" aria-labelledby="home-title">
        <div className="ga-content ga-lp-hero-grid">
          <motion.div className="ga-lp-hero-copy" {...enter}>
            <p className="ga-lp-kicker">Grand Azure · Hotel Management System</p>
            <h1 id="home-title">
              Smarter Hotel Management.
              <br />
              Seamless Daily Operations.
            </h1>
            <p className="ga-lp-lede">
              A unified workspace for hotel administrators and staff to manage
              guest records, room availability, reservations, billing, and daily
              hotel operations.
            </p>
            <div className="ga-lp-hero-actions">
              <Link className="ga-lp-cta" to="/staff/login">
                Staff Sign In <ArrowRight size={16} aria-hidden="true" />
              </Link>
              <Link className="ga-lp-cta-secondary" to="/admin/login">
                Admin Sign In <ArrowRight size={16} aria-hidden="true" />
              </Link>
            </div>
            <p className="ga-lp-hero-meta">
              Access is restricted to authorized administrators and hotel staff.
            </p>
            <div style={{ marginTop: "12px" }}>
              <BackendStatusIndicator compact />
            </div>
          </motion.div>

          <EditorialPhoto
            name="pms-hero-3d"
            alt="Three-dimensional architectural miniature of a boutique hotel with cutaway guest rooms and subtle gold property-management status nodes"
            priority
            className="ga-lp-hero-photo"
          />
        </div>
      </section>

      <section className="ga-lp-band ga-lp-surface" aria-label="Core hotel operations">
        <div className="ga-content ga-lp-split">
          <div className="ga-lp-media-col">
            <EditorialPhoto
              name="pms-operations-3d"
              alt="Isometric 3D hotel floor plan miniature showing guest rooms, navy and gold room keycards, a simplified reservation calendar grid and room availability indicators"
              className="ga-lp-editorial-photo"
            />
            <p className="ga-lp-caption">
              Front desk, room status, and daily operations managed in one shared workspace.
            </p>
          </div>

          <div className="ga-lp-chapters">
            <article className="ga-lp-chapter">
              <p className="ga-lp-kicker">01 · Reception &amp; Guest Records</p>
              <h2>Guest and reservation management</h2>
              <p>
                Store guest details, arrival schedules, room assignments, and stay
                notes in one place so reception staff can handle check-ins, booking
                updates, and returning stays accurately.
              </p>
            </article>

            <article className="ga-lp-chapter">
              <p className="ga-lp-kicker">02 · Room Status &amp; Operations</p>
              <h2>Room availability and daily hotel operations</h2>
              <p>
                Track live room status across arrivals, in-house stays, departures,
                and housekeeping so front desk and floor teams can prepare rooms on
                time.
              </p>
            </article>
          </div>
        </div>
      </section>

      <section className="ga-lp-band ga-lp-tinted" aria-labelledby="billing-title">
        <div className="ga-content ga-lp-split ga-lp-split-reverse">
          <div className="ga-lp-narrative">
            <p className="ga-lp-kicker">03 · Billing &amp; Shift Coordination</p>
            <h2 id="billing-title">Billing and operational coordination</h2>
            <p>
              Keep guest folios, service charges, and checkout payments linked to
              each reservation so staff and administrators have clear records across
              every shift.
            </p>
            <div className="ga-lp-notes">
              <div>
                <h3>Clear stay folios</h3>
                <p>
                  Keep room charges, adjustments, and payments organized under a
                  single reservation record through checkout.
                </p>
              </div>
              <div>
                <h3>Shift-to-shift continuity</h3>
                <p>
                  Give reception, housekeeping, and management the same up-to-date
                  information during every shift handover.
                </p>
              </div>
            </div>
          </div>

          <div className="ga-lp-media-col">
            <EditorialPhoto
              name="pms-billing-3d"
              alt="Isometric 3D composition of an invoice sheet, navy and gold calculator, financial analytics bar chart and organized operational record folders"
              className="ga-lp-editorial-photo"
            />
          </div>
        </div>
      </section>

      <section className="ga-lp-access" id="about" aria-labelledby="about-title">
        <div className="ga-content ga-lp-access-inner">
          <div className="ga-lp-access-copy">
            <p className="ga-lp-kicker">About Grand Azure</p>
            <h2 id="about-title">Authorized staff access</h2>
            <p>
              Grand Azure is an internal Hotel Management System for authorized
              administrators and hotel staff. Public account registration and online
              self-booking are not available; sign in with an administrator-issued
              staff account to open the workspace.
            </p>
          </div>

          <div className="ga-lp-access-action">
            <Link className="ga-lp-cta" to="/staff/login">
              Staff Sign In <ArrowRight size={16} aria-hidden="true" />
            </Link>
            <Link className="ga-lp-cta-secondary" to="/admin/login">
              Admin Sign In <ArrowRight size={16} aria-hidden="true" />
            </Link>
          </div>
        </div>
      </section>
    </div>
  );
}
