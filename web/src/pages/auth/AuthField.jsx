import { useState } from "react";
import { CircleAlert, Eye, EyeOff } from "lucide-react";

/** A labelled input with an icon, an inline error and, for passwords, a show/hide button. */
export function AuthField({ id, label, icon: Icon, error, type = "text", ...input }) {
  const [shown, setShown] = useState(false);
  const isPassword = type === "password";
  return (
    <div className="gk-field">
      <label htmlFor={id}>{label}</label>
      <div className="gk-input">
        <Icon size={18} aria-hidden="true" />
        <input
          id={id}
          type={isPassword && shown ? "text" : type}
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? `${id}-error` : undefined}
          {...input}
        />
        {isPassword && (
          <button
            type="button"
            aria-label={shown ? "Hide password" : "Show password"}
            aria-pressed={shown}
            onClick={() => setShown((v) => !v)}
          >
            {shown ? <EyeOff size={18} aria-hidden="true" /> : <Eye size={18} aria-hidden="true" />}
          </button>
        )}
      </div>
      {error && (
        <p className="gk-field-error" id={`${id}-error`}>
          <CircleAlert size={15} aria-hidden="true" /> {error}
        </p>
      )}
    </div>
  );
}

/** Moves focus to the first field that has an error. */
export function focusFirstError(form, errors) {
  const name = Object.keys(errors).find((key) => errors[key]);
  if (name) form.elements.namedItem(name)?.focus();
}
