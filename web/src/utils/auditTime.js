const show = new Intl.DateTimeFormat('en-IN', {
  dateStyle: 'medium',
  timeStyle: 'short',
  timeZone: 'Asia/Kolkata'
});

// The API sends ISO times for sign-ins and audit, and "22/12/2026 14:05:09 IST" for hotel operations.
export function parseTime(value) {
  const ist = /^(\d{2})\/(\d{2})\/(\d{4}) (\d{2}:\d{2}:\d{2}) IST$/.exec(String(value ?? ''));
  return new Date(ist ? `${ist[3]}-${ist[2]}-${ist[1]}T${ist[4]}+05:30` : value ?? NaN);
}

export const formatTime = value => {
  const time = parseTime(value);
  return Number.isNaN(time.getTime()) ? '—' : show.format(time);
};
