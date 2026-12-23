import { Link } from "react-router-dom";
import "./home.css";

export default function NotFound() {
  return (
    <section className="site-width lp-missing">
      <h1>We could not find that page</h1>
      <p>The link may be old or mistyped.</p>
      <Link className="gx-btn gx-gold" to="/">
        Go to the home page
      </Link>
    </section>
  );
}
