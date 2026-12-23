import { Suspense, lazy } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import PublicLayout from "./layouts/PublicLayout.jsx";
import Home from "./pages/public/Home.jsx";
import NotFound from "./pages/public/NotFound.jsx";
import { BackendReadinessProvider } from "./context/BackendReadinessContext.jsx";
import { SessionProvider } from "./context/SessionContext.jsx";
import { PortalLogin } from "./pages/auth/StaffLoginPage.jsx";
import SignUpPage from "./pages/auth/SignUpPage.jsx";
import "./pages/public/home.css";
import "./styles/auth.css";

// Only people who sign in need the workspace, so public pages do not download it.
const StaffWorkspace = lazy(() =>
  import("./layouts/StaffShell.jsx").catch(() => ({ default: WorkspaceNotLoaded })),
);

function WorkspaceNotLoaded() {
  return (
    <main className="site-width lp-missing" role="alert">
      <h1>The workspace did not load</h1>
      <p>Check your connection, then try again.</p>
      <button type="button" className="gx-btn gx-gold" onClick={() => window.location.reload()}>
        Try again
      </button>
    </main>
  );
}

export default function App() {
  return <BackendReadinessProvider><SessionProvider><Routes>
<Route path="admin/login" element={<PortalLogin mode="admin" />} />
<Route path="staff/login" element={<PortalLogin mode="staff" />} />
<Route path="login" element={<Navigate to="/staff/login" replace />} />
<Route path="signup" element={<SignUpPage />} />
<Route path="staff/*" element={<Suspense fallback={<p className="sr-only" role="status">Loading the workspace</p>}><StaffWorkspace /></Suspense>} />
<Route
  element={<PublicLayout />}><Route
  index
  element={<Home />} /><Route
  path="about"
  element={<Navigate
  to="/#about"
  replace />} /><Route
  path="rooms/*"
  element={<Navigate
  to="/#overview"
  replace />} />
{['register', 'stay', 'compare', 'checkout', 'confirmation/*', 'account/*', 'connection'].map(path => <Route
  key={path}
  path={path}
  element={<Navigate
  to="/"
  replace />} />)}
<Route path="*" element={<NotFound />} /></Route>
</Routes></SessionProvider></BackendReadinessProvider>;
}
