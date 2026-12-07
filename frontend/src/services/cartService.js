import { request } from './api.js'
export const getCart = () => request('/cart')
export const addCartItem = (productId, quantity = 1) => request('/cart', { method: 'POST', body: { productId, quantity } })
export const updateCartItem = (itemId, quantity) => request(`/cart/${itemId}`, { method: 'PUT', body: { quantity } })
export const removeCartItem = itemId => request(`/cart/${itemId}`, { method: 'DELETE' })
