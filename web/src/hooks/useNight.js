import { useEffect, useState } from "react";

const read = () => document.documentElement.dataset.theme === "dark";

/** True while the dark theme is on. Follows the theme button. */
export function useNight() {
  const [night, setNight] = useState(read);
  useEffect(() => {
    const update = () => setNight(read());
    const watch = new MutationObserver(update);
    watch.observe(document.documentElement, { attributeFilter: ["data-theme"] });
    update();
    return () => watch.disconnect();
  }, []);
  return night;
}
