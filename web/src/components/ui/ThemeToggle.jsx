import { useState, useEffect } from "react";
import { Moon, Sun } from "lucide-react";
export function ThemeButton() {
  const [dark, setDark] = useState(() => (() => {
    try {
      return document.documentElement.dataset.theme === 'dark' || !document.documentElement.dataset.theme && localStorage.getItem('ga-theme') === 'dark';
    } catch {
      return false;
    }
  })());
  useEffect(() => {
    document.documentElement.dataset.theme = dark ? 'dark' : 'light';
    try {
      localStorage.setItem('ga-theme', dark ? 'dark' : 'light');
    } catch {}
  }, [dark]);
  return <button
    className="icon-button"
    aria-label={dark ? 'Switch to light theme' : 'Switch to dark theme'}
    onClick={() => setDark(v => !v)}>{dark ? <Sun
    size={19} /> : <Moon
    size={19} />}</button>;
}
