import { hotelToday, nextDay } from "../../../utils/stay.js";
import { money, newUuid } from "../../../services/apiClient.js";
import { formatTime } from "../../../utils/auditTime.js";
export const labels = k => k.replaceAll('_', ' ').replace(/^./, c => c.toUpperCase());
export const defaults = v => v === 'TODAY' ? hotelToday() : v === 'NEXT_WEEK' ? Array.from({
  length: 7
}).reduce(d => nextDay(d), hotelToday()) : v === 'MONTH_START' ? hotelToday().slice(0, 8) + '01' : v === 'AUTO_REF' ? 'GA-' + newUuid() : v;
export const initial = fields => Object.fromEntries(fields.map(f => [f.key, defaults(f.default)]));
export const format = (key, value) => value == null ? '—' : typeof value === 'boolean' ? value ? 'Yes' : 'No' : ['price', 'recommended', 'stay_total', 'total_amount', 'total', 'room_amount', 'subtotal', 'discount', 'tax', 'received', 'refunded', 'due', 'amount', 'invoice_total', 'collections', 'refunds', 'net_collections', 'collected', 'counted', 'gross', 'min_rate', 'max_rate', 'open_folio_balance', 'room_rate_per_stay_night'].includes(key) ? money(Number(value)) : /^\d{4}-\d{2}-\d{2}$/.test(String(value)) ? String(value).split('-').reverse().join('/') : /^\d{4}-\d{2}-\d{2}T/.test(String(value)) ? formatTime(String(value)) : String(value);
