import { useEffect, useRef, useState } from "react";
import { Search } from "lucide-react";

/** Waits for a pause in typing before it asks the server. */
export function SearchBox({ value, onChange, name, hint, wait = 250 }) {
  const [text, setText] = useState(value);
  const send = useRef(onChange);
  send.current = onChange;
  useEffect(() => setText(value), [value]);
  useEffect(() => {
    if (text === value) return;
    const timer = setTimeout(() => send.current(text), wait);
    return () => clearTimeout(timer);
  }, [text]);
  return (
    <label className="fd-filter is-wide bl-search">
      <Search size={17} aria-hidden="true" />
      <input type="search" maxLength={120} aria-label={name} placeholder={hint} value={text} onChange={(e) => setText(e.target.value)} />
    </label>
  );
}
