import { request } from './api.js'

export const getBanners = () => request('/banners')
export const getProductReviews = id => request(`/products/${id}/reviews`)
export const submitProductReview = (id,body) => request(`/products/${id}/reviews`,{method:'POST',body})
export const updateProductReview = (id,body) => request(`/reviews/${id}`,{method:'PUT',body})
export const deleteProductReview = id => request(`/reviews/${id}`,{method:'DELETE'})
export const validateCoupon = (code,items) => request('/coupons/validate',{method:'POST',body:{code,items:items.map(({id,quantity})=>({productId:Number(id),quantity:Number(quantity)}))}})
export const getNotifications = () => request('/notifications')
export const getUnreadNotificationCount = () => request('/notifications/unread-count')
export const markNotificationRead = id => request(`/notifications/${id}/read`,{method:'PATCH'})
export const markAllNotificationsRead = () => request('/notifications/read-all',{method:'PATCH'})
export const deleteNotification = id => request(`/notifications/${id}`,{method:'DELETE'})
