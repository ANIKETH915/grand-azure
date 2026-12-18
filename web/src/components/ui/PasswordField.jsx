import { useState } from "react";
import { Eye, EyeOff } from "lucide-react";
export function Password({
  id,
  label,
  autoComplete,
  value,
  onChange
}) {
  const [show, setShow] = useState(false);
  return <div
    className="gx-field"><label
    htmlFor={id}>{label}</label><div
    className="gx-password"><input
    id={id}
    type={show ? 'text' : 'password'}
    autoComplete={autoComplete}
    value={value}
    onChange={onChange}
    required
    maxLength={72} /><button
    type="button"
    aria-label={`${show ? 'Hide' : 'Show'} ${label.toLowerCase()}`}
    onClick={() => setShow(v => !v)}>{show ? <EyeOff
    size={19} /> : <Eye
    size={19} />}</button></div></div>;
}
