import { useEffect, useRef } from "react";
import { X } from "lucide-react";

const openDialogs = [];
const FOCUSABLE = "button:not(:disabled),a[href],input:not(:disabled),select:not(:disabled),textarea:not(:disabled),summary";

/** Escape to close, focus kept inside, focus returned afterwards. Only the topmost dialog reacts. */
export function useDialog(onClose) {
  const ref = useRef(null);
  const close = useRef(onClose);
  close.current = onClose;

  useEffect(() => {
    const token = {};
    const returnTo = document.activeElement;
    openDialogs.push(token);
    document.body.classList.add("ga-locked");
    const box = ref.current;
    (box?.querySelector("form input, form select, [data-autofocus]") || box?.querySelector(FOCUSABLE))?.focus();

    const onKey = (e) => {
      if (openDialogs.at(-1) !== token) return;
      if (e.key === "Escape") {
        close.current?.();
      } else if (e.key === "Tab" && box) {
        const items = [...box.querySelectorAll(FOCUSABLE)].filter((el) => el.offsetParent !== null);
        if (!items.length) return;
        const first = items[0];
        const last = items.at(-1);
        if (e.shiftKey && document.activeElement === first) {
          e.preventDefault();
          last.focus();
        } else if (!e.shiftKey && document.activeElement === last) {
          e.preventDefault();
          first.focus();
        }
      }
    };
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("keydown", onKey);
      openDialogs.splice(openDialogs.indexOf(token), 1);
      if (!openDialogs.length) document.body.classList.remove("ga-locked");
      if (returnTo?.isConnected) returnTo.focus?.({ preventScroll: true });
    };
  }, []);

  return ref;
}

/** variant: "sheet" slides in from the right for forms, "center" is a short question or preview. */
export function Dialog({ title, note, variant = "center", wide = false, busy = false, className = "", onClose, children }) {
  const dismiss = () => {
    if (!busy) onClose();
  };
  const ref = useDialog(dismiss);
  return (
    <div
      className={`pms-modal-backdrop is-${variant} ${className}`.trim()}
      role="dialog"
      aria-modal="true"
      aria-label={title}
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) dismiss();
      }}
    >
      <div className={"pms-modal" + (wide ? " pms-modal-wide" : "")} ref={ref}>
        <div className="pms-modal-head ga-no-print">
          <div>
            <h2>{title}</h2>
            {note && <p>{note}</p>}
          </div>
          <button type="button" className="icon-button" aria-label="Close" disabled={busy} onClick={dismiss}>
            <X size={20} />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}
