import { request } from './api.js'

export const getProfile = () => request('/auth/me')
