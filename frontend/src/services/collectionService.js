import { request } from './api.js'

export const getCollections = () => request('/collections')
