import { useLayoutEffect, useRef, useState } from "react";

/**
 * The gold line from the picked guest to their document. Both ends are measured, so it follows
 * scrolling, resizing and a change of guest, and it hides when the picked row is out of sight.
 */
export function Connector({ stamp }) {
  const ref = useRef(null);
  const [line, setLine] = useState(null);

  useLayoutEffect(() => {
    const desk = ref.current.parentElement;
    const measure = () => {
      const row = desk.querySelector(".gs-entry.is-on")?.getBoundingClientRect();
      const list = desk.querySelector(".gs-list")?.getBoundingClientRect();
      const end = desk.querySelector(".gs-doc .gs-contact")?.getBoundingClientRect();
      const box = desk.getBoundingClientRect();
      const width = end && list ? desk.querySelector(".gs-doc").getBoundingClientRect().left - list.right : 0;
      const y = row && row.top + row.height / 2;
      if (!row || !end?.width || width < 12 || y < list.top + 6 || y > list.bottom - 6) return setLine(null);
      const next = { x: list.right - box.left, width, from: y - box.top, to: end.top + 34 - box.top };
      setLine((old) => (old && Object.keys(next).every((k) => Math.abs(old[k] - next[k]) < 0.5) ? old : next));
    };
    measure();
    const sizes = new ResizeObserver(measure);
    desk.querySelectorAll(".gs-list, .gs-doc").forEach((el) => sizes.observe(el));
    sizes.observe(desk);
    // Scrolling does not bubble; listening on the way down hears the list and the page alike.
    document.addEventListener("scroll", measure, { capture: true, passive: true });
    return () => {
      sizes.disconnect();
      document.removeEventListener("scroll", measure, { capture: true });
    };
  }, [stamp]);

  let drawing = null;
  if (line) {
    const { width: w, from, to } = line;
    const mid = w / 2;
    const down = to >= from ? 1 : -1;
    const r = Math.min(9, mid - 1, Math.abs(to - from) / 2);
    drawing = (
      <>
        <path d={`M0 ${from}H${mid - r}Q${mid} ${from} ${mid} ${from + r * down}V${to - r * down}Q${mid} ${to} ${mid + r} ${to}H${w}`} />
        <circle cx="0" cy={from} r="4" />
        <circle cx={w} cy={to} r="4" />
      </>
    );
  }
  return (
    <svg ref={ref} className="gs-connector" style={line ? { left: line.x, width: line.width } : undefined} aria-hidden="true">
      {drawing}
    </svg>
  );
}
