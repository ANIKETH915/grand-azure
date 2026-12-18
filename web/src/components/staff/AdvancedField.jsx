import { labels } from "../../pages/staff/advanced/advancedFormat.js";
export function Field({
  field,
  value,
  onChange,
  choices
}) {
  const list = field.choices?.map(x => ({
    value: x,
    label: labels(x)
  })) || choices;
  return <label
    className="ga-advanced-field"><span>{field.label}</span>{list ? <select
    value={value}
    onChange={e => onChange(e.target.value)}
    required><option
    value="">Select…</option>{value && !list.some(x => x.value === value) && <option
    value={value}>#{value} (selected)</option>}{list.map(x => <option
    key={x.value}
    value={x.value}>{x.label}</option>)}</select> : <input
    type={field.kind === 'date' ? 'date' : 'text'}
    inputMode={field.kind === 'number' ? 'decimal' : undefined}
    value={value}
    onChange={e => onChange(e.target.value)}
    maxLength={field.kind === 'date' ? undefined : 255} />}</label>;
}
