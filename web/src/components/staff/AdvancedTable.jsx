import { Inbox } from "lucide-react";
import { labels, format } from "../../pages/staff/advanced/advancedFormat.js";
import { Status } from "./WorkspaceUI.jsx";

const STATUS_COLUMNS = new Set([
  "status",
  "booking_status",
  "payment_status",
  "priority",
  "closing_status",
]);

export function Table({ rows, columns, selected, choose, selectable = true }) {
  const keys = columns?.length
    ? columns
    : [...new Set(rows.flatMap(Object.keys))].filter((k) => k !== "snapshot");

  if (!rows.length) {
    return (
      <div className="pms-empty">
        <Inbox size={20} aria-hidden="true" />
        <span>No records available for this selection.</span>
      </div>
    );
  }

  return (
    <div className="gx-table-scroll" tabIndex={0}>
      <table className={"gx-table ga-advanced-table" + (selectable ? " is-selectable" : "")}>
        <thead>
          <tr>
            {selectable && <th scope="col">Select</th>}
            {keys.map((k) => (
              <th scope="col" key={k}>
                {labels(k)}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((r, i) => (
            <tr
              key={i}
              className={selectable && selected === i ? "ga-selected" : ""}
              onClick={selectable ? () => choose(i) : undefined}
            >
              {selectable && (
                <td>
                  <input
                    type="radio"
                    name="advanced-record"
                    aria-label={"Select row " + (i + 1)}
                    checked={selected === i}
                    onChange={() => choose(i)}
                  />
                </td>
              )}
              {keys.map((k) => (
                <td key={k}>
                  {STATUS_COLUMNS.has(k) && r[k] ? (
                    <Status value={r[k]} />
                  ) : (
                    format(k, r[k])
                  )}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
