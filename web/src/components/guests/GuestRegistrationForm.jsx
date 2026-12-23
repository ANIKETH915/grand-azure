import { useEffect, useRef, useState } from "react";
import { motion } from "motion/react";
import { AlertCircle, Mail, MapPin, Phone, UserRound } from "lucide-react";
import { useMutation } from "../../hooks/useMutation.js";
import { Feedback } from "../staff/WorkspaceUI.jsx";
import { ArchEmblem } from "../workspace/WorkspaceSidebar.jsx";
import { CornerMotif } from "./parts.jsx";

// The same shape the server accepts, so a mistake shows beside the field.
const EMAIL = /^[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9-]+(?:\.[a-z0-9-]+)+$/i;
const CHECKS = {
  fullName: (v) => (v ? "" : "Enter the guest’s full name."),
  email: (v) => (!v ? "Enter an email address." : EMAIL.test(v) ? "" : "Enter a full email address, like name@example.com."),
};

/** Adds a guest, or changes one when `guest` is given. */
export function GuestRegistrationForm({ guest, onSaved, onCancel }) {
  const m = useMutation();
  const form = useRef(null);
  const here = useRef(true);
  const [errors, setErrors] = useState({});

  useEffect(() => {
    here.current = true;
    form.current.elements.fullName.focus();
    return () => {
      here.current = false;
    };
  }, []);

  const value = (name) => form.current.elements[name].value.trim();
  const check = (name) => CHECKS[name]?.(value(name)) || "";

  function submit(e) {
    e.preventDefault();
    const found = Object.fromEntries(Object.keys(CHECKS).map((name) => [name, check(name)]));
    setErrors(found);
    const first = Object.keys(found).find((name) => found[name]);
    if (first) return form.current.elements[first].focus();
    m.run(
      guest ? "/guests/" + guest.customerId : "/guests",
      {
        method: guest ? "PUT" : "POST",
        body: {
          fullName: value("fullName"),
          email: value("email"),
          phone: value("phone") || null,
          address: value("address") || null,
        },
      },
      (data) => onSaved(data, here.current)
    );
  }

  const field = (name, title, Icon, props) => (
    <div className="gs-field">
      <label htmlFor={"gs-" + name}>
        {title} {props.required ? <i aria-hidden="true">*</i> : <small>(optional)</small>}
      </label>
      <span className={errors[name] ? "is-bad" : undefined}>
        <Icon size={17} aria-hidden="true" />
        <input
          id={"gs-" + name}
          name={name}
          autoComplete="off"
          defaultValue={guest?.[name] || ""}
          aria-invalid={errors[name] ? true : undefined}
          aria-describedby={errors[name] ? `gs-${name}-error` : undefined}
          onBlur={() => value(name) && setErrors((x) => ({ ...x, [name]: check(name) }))}
          onChange={() => errors[name] && setErrors((x) => ({ ...x, [name]: check(name) }))}
          {...props}
        />
      </span>
      {errors[name] && (
        <p id={`gs-${name}-error`} role="alert">
          <AlertCircle size={14} aria-hidden="true" /> {errors[name]}
        </p>
      )}
    </div>
  );

  return (
    <motion.section
      className="gs-form"
      aria-labelledby="gs-form-title"
      initial={{ opacity: 0, y: 8 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.22 }}
    >
      <CornerMotif />
      <header>
        <ArchEmblem />
        <h1 id="gs-form-title">{guest ? "Edit guest" : "Guest registration"}</h1>
        <p>{guest ? `Guest #${guest.customerId}` : "Add a guest so you can book a room for them."}</p>
      </header>
      <form ref={form} noValidate onSubmit={submit}>
        {/* The server's own words are general; an email in use is what a clash means here. */}
        <Feedback m={{ error: /conflict/i.test(m.error) ? `${m.error} Check that no other guest already has this email.` : m.error }} />
        <fieldset disabled={m.busy}>
          <legend>Guest</legend>
          {field("fullName", "Full name", UserRound, { required: true, maxLength: 120 })}
        </fieldset>
        <fieldset disabled={m.busy} className="is-pair">
          <legend>Contact</legend>
          {field("email", "Email", Mail, { required: true, type: "email", maxLength: 254 })}
          {field("phone", "Phone", Phone, { type: "tel", maxLength: 32, placeholder: "+91" })}
        </fieldset>
        <fieldset disabled={m.busy}>
          <legend>Home</legend>
          {field("address", "Address", MapPin, { maxLength: 500 })}
        </fieldset>
        <div className="gs-form-actions">
          <button className="gx-btn gx-gold" disabled={m.busy}>
            {m.busy ? "Saving…" : guest ? "Save changes" : "Register guest"}
          </button>
          <button type="button" className="gx-btn gx-outline" disabled={m.busy} onClick={onCancel}>
            Cancel
          </button>
        </div>
      </form>
    </motion.section>
  );
}
