import { useState } from "react";
import { useSession } from "../../../context/SessionContext.jsx";
import modules from "./config/modules.js";
import { Module } from "./AdvancedModule.jsx";
import "./advanced.css";

const GROUP_DESCRIPTIONS = {
  Billing: "Manage guest folios, service charges, payment receipts, refunds, and PDF invoices.",
  "Smart tools": "Review room allocation rankings, demand-based rate recommendations, and seasonal pricing rules.",
  Operations: "Coordinate floor readiness, stay calendar, housekeeping, maintenance, guest requests, and inventory.",
  "Reports & settings": "Financial analytics, daily reconciliation closing, hotel configuration, and operational activity logs.",
};

export default function AdvancedWorkspace({ group }) {
  const { call, account } = useSession();
  const views = modules[group].filter((v) => !v.admin || account.role === "ADMIN");
  const incoming =
    group === "Billing"
      ? new URLSearchParams(window.location.search).get("booking") || ""
      : "";
  const [tab, setTab] = useState(incoming ? 1 : 0);
  const [booking, setBooking] = useState(incoming);
  const v = views[tab] || views[0];

  return (
    <section className="ga-advanced">
      <header className="pms-head">
        <div className="pms-head-text">
          <h1>{group}</h1>
          <p>{GROUP_DESCRIPTIONS[group] || "Shared live hotel operational records."}</p>
        </div>
      </header>

      <div className="ga-module-tabs" role="tablist" aria-label={group}>
        {views.map((x, i) => (
          <button
            key={x.label}
            type="button"
            role="tab"
            aria-selected={v === x}
            className={"ga-module-tab" + (v === x ? " active" : "")}
            onClick={() => setTab(i)}
          >
            {x.label}
          </button>
        ))}
      </div>

      <Module
        key={v.label}
        view={v}
        booking={booking}
        setBooking={setBooking}
        openTab={(key) => {
          const i = views.findIndex((x) => x.key === key);
          if (i >= 0) setTab(i);
        }}
        admin={account.role === "ADMIN"}
        call={call}
      />
    </section>
  );
}
