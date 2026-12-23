const DAY = 86400000;
export function hotelToday(now = new Date()) {
  const parts = new Intl.DateTimeFormat('en-CA', {timeZone:'Asia/Kolkata', year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(now);
  const get = (type) => parts.find(p => p.type === type)?.value;
  return `${get('year')}-${get('month')}-${get('day')}`;
}
function parseDate(s) {
  if (typeof s !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(s)) return NaN;
  const t = Date.parse(`${s}T00:00:00Z`);
  return Number.isFinite(t) && new Date(t).toISOString().slice(0,10) === s ? t : NaN;
}
export function nextDay(s) {
  const t = parseDate(s); return Number.isFinite(t) ? new Date(t+DAY).toISOString().slice(0,10) : '';
}
export function addDays(s, n) {
  const t = parseDate(s); return Number.isFinite(t) ? new Date(t+n*DAY).toISOString().slice(0,10) : '';
}
