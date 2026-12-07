import { request } from './api.js'
export const createOrder = payload => request('/orders', { method: 'POST', body: payload })
export const getOrders = () => request('/orders')
export const getOrder = id => request(`/orders/${id}`)
