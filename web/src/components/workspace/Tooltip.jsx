import { useCallback, useEffect, useId, useState } from "react";
import { createPortal } from "react-dom";

const GAP = 10;

/**
 * One floating note, shared by any number of triggers.
 * Spread `tip(content)` on a control, and render `bubble` once beside them.
 */
export function useTooltip(side = "top") {
  const id = useId();
  const [open, setOpen] = useState(null);
  const hide = useCallback(() => setOpen(null), []);

  useEffect(() => {
    if (!open) return;
    const onKey = (e) => e.key === "Escape" && hide();
    window.addEventListener("keydown", onKey);
    window.addEventListener("scroll", hide, true);
    window.addEventListener("resize", hide);
    return () => {
      window.removeEventListener("keydown", onKey);
      window.removeEventListener("scroll", hide, true);
      window.removeEventListener("resize", hide);
    };
  }, [open, hide]);

  function show(el, content, key) {
    const r = el.getBoundingClientRect();
    if (side === "right") {
      setOpen({ key, content, side, left: r.right + GAP, top: r.top + r.height / 2 });
      return;
    }
    const below = r.top < 150;
    const left = Math.min(Math.max(r.left + r.width / 2, 128), window.innerWidth - 128);
    setOpen({ key, content, side: below ? "bottom" : "top", left, top: below ? r.bottom + GAP : r.top - GAP });
  }

  const tip = (content, key) =>
    content
      ? {
          onPointerEnter: (e) => e.pointerType !== "touch" && show(e.currentTarget, content, key),
          onPointerLeave: hide,
          onFocus: (e) => e.currentTarget.matches(":focus-visible") && show(e.currentTarget, content, key),
          onBlur: hide,
          "aria-describedby": open && open.key === key ? id : undefined,
        }
      : {};

  const bubble =
    open &&
    createPortal(
      <div className={"ws-tip is-" + open.side} role="tooltip" id={id} style={{ left: open.left, top: open.top }}>
        {open.content}
      </div>,
      document.body
    );

  return { tip, bubble, hide };
}
