import { clearAccessToken, request, storeAccessToken } from './api.js'
export const register = async payload => {
  const username = payload.username || payload.fullName?.trim().toLowerCase().replace(/[^a-z0-9]+/g, '.').replace(/^\.|\.$/g, '').slice(0, 50)
  return request('/auth/register', { method: 'POST', body: { username, email: payload.email, password: payload.password } })
}
export const login = async payload => {
  const result = await request('/auth/login', { method: 'POST', body: payload })
  if (!result?.accessToken) throw new Error('The server did not return a login token. Please try again.')
  storeAccessToken(result.accessToken)
  return result
}
export const logout = clearAccessToken
export const verifyEmail = payload => request('/auth/verify-email', { method: 'POST', body: payload })
export const resendVerification = payload => request('/auth/resend-verification', { method: 'POST', body: payload })
// Password recovery sends email synchronously, so allow extra time for SMTP
// and a sleeping production backend to respond.
export const forgotPassword = payload => request('/auth/forgot-password', { method: 'POST', body: payload, timeoutMs: 30000 })
export const verifyResetOtp = payload => request('/auth/verify-reset-otp', { method: 'POST', body: payload })
export const resetPassword = payload => request('/auth/reset-password', { method: 'POST', body: payload })
