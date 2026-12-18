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
export function validateStay({checkIn, checkOut, guests}, today = hotelToday()) {
  const errors = {};
  const start = parseDate(checkIn), end = parseDate(checkOut);
  const nights = (end-start)/DAY;
  if (!Number.isFinite(start) || checkIn < today) errors.checkIn = 'Choose today or a future check-in date.';
  if (!Number.isFinite(end) || !Number.isFinite(nights) || nights < 1) errors.checkOut = 'Check-out must be after check-in.';
  else if (nights > 30) errors.checkOut = 'Choose up to 30 nights for this preview.';
  if (!/^[1-6]$/.test(String(guests))) errors.guests = 'Choose between one and six guests.';
  return { errors, valid: Object.keys(errors).length === 0, nights };
}
export function formatStayDate(value) {
  return new Intl.DateTimeFormat('en-IN',{dateStyle:'long',timeZone:'UTC'}).format(new Date(parseDate(value)));
}
