const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const parts = s => typeof s === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(s) ? s.split('-').map(Number) : null;
const utc = s => new Date(s + 'T00:00:00Z');

// 2026-12-22 -> 22 Dec 2026
export const formatDate = s => {
  const p = parts(s);
  return p ? `${p[2]} ${MONTHS[p[1] - 1]} ${p[0]}` : '—';
};

// Repeats the month or year only when the two dates differ: 22 – 24 Dec 2026
export const formatStay = (from, to) => {
  const a = parts(from), b = parts(to);
  if (!a || !b) return `${formatDate(from)} – ${formatDate(to)}`;
  if (a[0] !== b[0]) return `${formatDate(from)} – ${formatDate(to)}`;
  if (a[1] !== b[1]) return `${a[2]} ${MONTHS[a[1] - 1]} – ${formatDate(to)}`;
  return `${a[2]} – ${formatDate(to)}`;
};

export const countNights = (from, to) => parts(from) && parts(to) ? Math.round((utc(to) - utc(from)) / 86400000) : 0;
export const nightsText = (from, to) => {
  const n = countNights(from, to);
  return `${n} ${n === 1 ? 'night' : 'nights'}`;
};
export const weekday = (s, style = 'short') => parts(s) ? new Intl.DateTimeFormat('en-IN', { weekday: style, timeZone: 'UTC' }).format(utc(s)) : '';

// Bill lines arrive as "Room 102 | 2026-12-20 to 2026-12-22"
export const readableLine = text => String(text ?? '').replace(
  /\s*\|?\s*(\d{4}-\d{2}-\d{2}) to (\d{4}-\d{2}-\d{2})/, (_, from, to) => `, ${formatStay(from, to)}`);
