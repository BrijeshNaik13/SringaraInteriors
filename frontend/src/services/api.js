const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/$/, '')
const REQUEST_TIMEOUT_MS = Number(import.meta.env.VITE_API_TIMEOUT_MS) || 15000
const TOKEN_KEY = 'shringara-access-token'
const PUBLIC_AUTH_ENDPOINTS = new Set([
  '/auth/register', '/auth/login', '/auth/verify-email', '/auth/resend-verification',
  '/auth/forgot-password', '/auth/verify-reset-otp', '/auth/reset-password',
])
const PUBLIC_NO_TOKEN_ENDPOINTS = new Set(['/assistant/chat'])

export function getAccessToken() {
  return localStorage.getItem(TOKEN_KEY)
}

export const isAuthenticated = () => Boolean(getAccessToken())
export const storeAccessToken = token => localStorage.setItem(TOKEN_KEY, token)
export const clearAccessToken = () => localStorage.removeItem(TOKEN_KEY)

export class ApiError extends Error { constructor(message, status, body) { super(message); this.name = 'ApiError'; this.status = status; this.body = body; this.code = body?.code || null } }
export async function request(path, options = {}) {
  const { timeoutMs = REQUEST_TIMEOUT_MS, skipAuth = false, ...fetchOptions } = options
  const token = skipAuth ? null : getAccessToken()
  const headers = new Headers(options.headers || {})
  if (options.body && !(options.body instanceof FormData)) headers.set('Content-Type', 'application/json')
  const method = (fetchOptions.method || 'GET').toUpperCase()
  const isPublicAuthRequest = method === 'POST' && PUBLIC_AUTH_ENDPOINTS.has(path.split('?')[0])
  const isPublicNoTokenRequest = method === 'POST' && PUBLIC_NO_TOKEN_ENDPOINTS.has(path.split('?')[0])
  const sendsAccessToken = Boolean(token && !skipAuth && !isPublicAuthRequest && !isPublicNoTokenRequest)
  if (sendsAccessToken) headers.set('Authorization', `Bearer ${token}`)
  let response
  const controller = new AbortController()
  const timeout = setTimeout(() => controller.abort(new DOMException('Request timed out', 'TimeoutError')), timeoutMs)
  const signal = fetchOptions.signal ? AbortSignal.any([fetchOptions.signal, controller.signal]) : controller.signal
  try {
    response = await fetch(`${API_BASE_URL}${path}`, { ...fetchOptions, headers, signal, body: fetchOptions.body && typeof fetchOptions.body !== 'string' && !(fetchOptions.body instanceof FormData) ? JSON.stringify(fetchOptions.body) : fetchOptions.body })
  } catch (error) {
    if (error?.name === 'AbortError' || error?.name === 'TimeoutError') {
      throw new ApiError(`The server did not respond within ${Math.round(timeoutMs / 1000)} seconds. Please retry.`, 0, null)
    }
    throw new ApiError('Unable to connect to the Shringara server. Check that the backend is running, then retry.', 0, null)
  } finally {
    clearTimeout(timeout)
  }
  if (response.status === 204) return null
  const body = await response.json().catch(() => null)
  if (!response.ok) {
    if (response.status === 401 && sendsAccessToken) clearAccessToken()
    const fieldMessage = body?.fields && Object.values(body.fields).find(Boolean)
    const fallback = {
      401: 'Your session has expired. Please sign in again.',
      403: 'You do not have permission to perform this action.',
      404: 'The requested item or page was not found.',
      409: 'This change conflicts with existing data. Review the details and try again.',
    }[response.status] || (response.status >= 500 ? 'The server could not complete this request. Please try again.' : `Request failed (${response.status}).`)
    throw new ApiError(fieldMessage || body?.message || fallback, response.status, body)
  }
  return body
}
