import { useState } from "react";
import { useNight } from "../../hooks/useNight.js";

/** Day or night pictures, following the theme. The other set is only downloaded once it's needed. */
function useLight() {
  const light = useNight() ? "night" : "day";
  const [seen, setSeen] = useState([light]);
  if (!seen.includes(light)) setSeen([...seen, light]);
  return [light, seen];
}

const size = { width: 1536, height: 1152, alt: "" };

/**
 * The hotel hall behind the sign-in card. Signing in as staff opens the left door, as admin the right one.
 * The open and closed pictures are identical apart from the doors, so each door is just its half fading in.
 */
export function Hall({ mode }) {
  const [light, seen] = useLight();
  return seen.map((l) => (
    <div key={l} className={"gk-light" + (l === light ? " is-on" : "")}>
      {mode === "new" ? (
        <img src={`/auth/reception-${l}.webp`} {...size} fetchPriority="high" />
      ) : (
        <>
          <img src={`/auth/doors-closed-${l}.webp`} {...size} fetchPriority="high" />
          {["staff", "admin"].map((side) => (
            <img
              key={side}
              className={`gk-door gk-door-${side}` + (side === mode ? " is-open" : "")}
              src={`/auth/doors-open-${l}.webp`}
              {...size}
            />
          ))}
        </>
      )}
    </div>
  ));
}
