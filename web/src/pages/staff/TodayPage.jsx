import { Info } from "lucide-react";
import { useSession } from "../../context/SessionContext.jsx";
import { greeting, useToday } from "../../hooks/useToday.js";
import { formatDate, weekday } from "../../utils/displayDate.js";
import { OperationalSummary } from "../../components/workspace/OperationalSummary.jsx";
import { GuestMovement } from "../../components/workspace/GuestMovement.jsx";
import { SetupGuide } from "../../components/admin/SetupGuide.jsx";
import { ManagerSummary } from "../../components/admin/ManagerSummary.jsx";
import { RoomMap } from "../../components/workspace/RoomMap.jsx";
import { ForecastChart } from "../../components/workspace/ForecastChart.jsx";

/** The Today page. Administrators also see the day's money. */
export function TodayPage() {
  const { isDemo } = useSession();
  const data = useToday();
  const { account, today, canRooms } = data;

  return (
    <div className="ws-today">
      <header className="ws-heading">
        <p>
          {weekday(today, "long")}, {formatDate(today)} <i aria-hidden="true" /> {greeting()}, {account.fullName}
        </p>
        <h1>Today’s Operations</h1>
        {isDemo && (
          <span className="ws-demo-note">
            <Info size={15} aria-hidden="true" />
            Demo hotel: payments are not real, and everything is deleted when it ends.
          </span>
        )}
      </header>
      {account.role === "ADMIN" && !isDemo && <SetupGuide />}
      <OperationalSummary data={data} />
      {account.role === "ADMIN" && <ManagerSummary today={today} />}
      <div className="ws-board">
        <div className="ws-column">
          <GuestMovement data={data} />
          <ForecastChart data={data} />
        </div>
        {canRooms && <RoomMap data={data} />}
      </div>
    </div>
  );
}
