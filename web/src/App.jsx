import { Navigate, Route, Routes } from "react-router-dom";
import PublicLayout from "./layouts/PublicLayout.jsx";
import Home from "./pages/public/Home.jsx";
import NotFound from "./pages/public/NotFound.jsx";
import { BackendReadinessProvider } from "./context/BackendReadinessContext.jsx";
import { SessionProvider } from "./context/SessionContext.jsx";
import Auth, { AdminLoginPage, StaffLoginPage } from "./pages/auth/StaffLoginPage.jsx";
import StaffWorkspace from "./layouts/StaffShell.jsx";
import "./styles/auth.css";
import "./styles/staff.css";
export default function App() {
  return <BackendReadinessProvider><SessionProvider><Routes>
<Route path="admin/login" element={<AdminLoginPage />} />
<Route path="staff/login" element={<StaffLoginPage />} />
<Route path="login" element={<Auth />} />
<Route path="staff/*" element={<StaffWorkspace />} />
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
