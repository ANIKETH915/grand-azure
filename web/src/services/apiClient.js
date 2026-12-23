// Configured API base URL for Vercel production, or same-origin Vite proxy ('/api/v1') locally.
export function resolveApiBase(configured = import.meta.env?.VITE_API_BASE_URL) {
  const raw = String(configured || '').trim();
  if (!raw) return '/api/v1';
  let url;
  try {
    url = new URL(raw);
  } catch {
    throw new Error('Service configuration is invalid.');
  }
  const host = url.hostname.toLowerCase();
  const isLoopback = host === '127.0.0.1' || host === 'localhost' || host === '[::1]' || host === '::1';
  if (url.protocol !== 'https:' && !(isLoopback && url.protocol === 'http:')) {
    throw new Error('A secure HTTPS connection is required.');
  }
  const basePath = url.pathname.replace(/\/+$/, '');
  const apiPath = basePath.endsWith('/api/v1') ? basePath : basePath + '/api/v1';
  return url.origin + apiPath;
}

const API_BASE = resolveApiBase();

export class ApiError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

export function safeErrorMessage(error, fallback = 'Something went wrong. Please try again.') {
  if (error instanceof ApiError && error.message) {
    return error.message;
  }
  return fallback;
}

export function messageForHttpStatus(status, mode = 'private', resolvedPath = '') {
  if (resolvedPath === '/demo/session') {
    if (status === 404) {
      return 'Live demo mode is currently unavailable.';
    }
    if (status === 429) {
      return 'Demo session limit reached. Please wait a moment and try again.';
    }
  }
  return {
    400: 'Please check the details and dates you entered, then try again.',
    401: mode === 'demo'
      ? 'Your demo session has expired or is no longer active.'
      : 'Your sign-in session has expired or the credentials are incorrect.',
    403: 'You do not have permission to perform this action.',
    404: 'The requested record could not be found.',
    409: mode === 'demo'
      ? 'This update conflicts with an existing booking, room status, billing rule, or demo limit.'
      : 'This update conflicts with an existing booking, room status, or billing rule.',
    429: 'Too many requests. Please wait a moment and try again.',
    500: 'Something went wrong. Please try again later.',
    502: 'The service is temporarily unavailable. Please try again.',
    503: 'The service is temporarily unavailable. Please try again.',
    504: 'This is taking longer than expected. Please try again.',
  }[status] || 'Something went wrong. Please try again.';
}

// The API answers a rejected change with a short reason, such as "The room is already booked for these dates."
async function serverReason(response) {
  if (![400, 403, 404, 409, 429].includes(response.status) || !response.headers.get('content-type')?.includes('application/json')) return '';
  try {
    const text = (await response.json())?.error;
    return typeof text === 'string' && text.trim().length <= 200 ? text.trim() : '';
  } catch {
    return '';
  }
}

const DEMO_DIRECT_PATHS = new Set([
  '/demo/session',
  '/demo/me',
  '/demo/auth/me',
  '/demo/samples',
  '/demo/dashboard',
  '/demo/audit',
]);

function isSupportedHotelDemoPath(pathname) {
  if (pathname === '/auth/me' || pathname === '/audit' || pathname === '/dashboard') return true;
  if (['/access/admin', '/access/finance', '/access/reception', '/access/housekeeping'].includes(pathname)) return true;
  if (pathname === '/staff' || /^\/staff\/[1-9]\d*(?:\/(?:active|reset-password))?$/.test(pathname)) return true;
  if (pathname === '/rooms' || pathname === '/rooms/available' || /^\/rooms\/[1-9]\d*(?:\/status)?$/.test(pathname)) return true;
  if (pathname === '/guests' || /^\/guests\/[1-9]\d*$/.test(pathname)) return true;
  if (pathname === '/bookings' || /^\/bookings\/[1-9]\d*(?:\/(?:cancel|check-in|check-out))?$/.test(pathname)) return true;
  if (/^\/operations\/[a-z0-9-]+(?:\/[1-9]\d*)?$/.test(pathname)) return true;
  return false;
}

export function resolveRequestPath(path, mode = 'private') {
  if (typeof path !== 'string' || !path.startsWith('/') || path.startsWith('//')) {
    throw new ApiError(400, 'Invalid API path.');
  }
  const qIndex = path.indexOf('?');
  const pathname = qIndex >= 0 ? path.slice(0, qIndex) : path;
  const query = qIndex >= 0 ? path.slice(qIndex) : '';

  if (mode === 'demo') {
    if (DEMO_DIRECT_PATHS.has(pathname)) return pathname + query;
    if (isSupportedHotelDemoPath(pathname)) return '/demo' + pathname + query;
    throw new ApiError(403, 'This action is restricted or unavailable in Demo Mode.');
  }

  if (pathname === '/demo' || pathname.startsWith('/demo/')) {
    throw new ApiError(403, 'Demo endpoints cannot be called from a private session.');
  }
  return pathname + query;
}

export async function request(path, {
  token,
  mode = 'private',
  method = 'GET',
  body,
  signal,
  timeout = 15000
} = {}) {
  const resolvedPath = resolveRequestPath(path, mode);
  const controller = new AbortController();
  const abort = () => controller.abort();
  if (signal?.aborted) abort(); else signal?.addEventListener('abort', abort, { once: true });
  const timer = setTimeout(abort, timeout);
  try {
    const response = await fetch(API_BASE + resolvedPath, {
      method,
      headers: {
        Accept: 'application/json',
        ...(token ? { Authorization: 'Bearer ' + token } : {}),
        ...(body !== undefined ? { 'Content-Type': 'application/json' } : {})
      },
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: controller.signal,
      credentials: 'omit',
      cache: 'no-store',
      redirect: 'error'
    });
    if (!response.ok) {
      const reason = resolvedPath === '/demo/session' ? '' : await serverReason(response);
      throw new ApiError(response.status, reason || messageForHttpStatus(response.status, mode, resolvedPath));
    }
    if (response.status === 204 || response.headers.get('content-length') === '0') {
      return null;
    }
    if (!response.headers.get('content-type')?.includes('application/json')) {
      throw new ApiError(0, 'Received an unexpected response. Please try again.');
    }
    return await response.json();
  } catch (e) {
    if (e instanceof ApiError) throw e;
    if (signal?.aborted) throw e;
    throw new ApiError(0, 'Unable to connect right now. If you just submitted a change, refresh the page before trying again.');
  } finally {
    clearTimeout(timer);
    signal?.removeEventListener('abort', abort);
  }
}

export function newUuid() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  const bytes = new Uint8Array(16);
  if (typeof crypto !== 'undefined' && typeof crypto.getRandomValues === 'function') {
    crypto.getRandomValues(bytes);
  } else {
    for (let i = 0; i < 16; i++) bytes[i] = Math.floor(Math.random() * 256);
  }
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

export const money = value => {
  if (value === null || value === undefined || value === '' || typeof value === 'boolean') return '—';
  const n = typeof value === 'string' ? Number(value.trim()) : value;
  const whole = typeof n === 'number' && Math.abs(n - Math.round(n)) < 0.005;
  return typeof n === 'number' && Number.isFinite(n) ? new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    // Whole rupees read faster; paise appear only when there are some.
    minimumFractionDigits: whole ? 0 : 2,
    maximumFractionDigits: whole ? 0 : 2
  }).format(n) : '—';
};

export const label = value => String(value ?? '').toLowerCase().replace(/_/g, ' ').replace(/^./, c => c.toUpperCase());
