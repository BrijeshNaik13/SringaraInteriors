import { request } from './api.js'

export const createPaymentOrder = (items,couponCode='') => request('/payments/create-order', {
  method: 'POST',
  timeoutMs: 70000,
  body: { items: items.map(({ id, quantity }) => ({ productId: Number(id), quantity: Number(quantity) })), couponCode:couponCode||null },
})

export const verifyPayment = (response, verificationToken, delivery) => request('/payments/verify', {
  method: 'POST',
  timeoutMs: 70000,
  skipAuth: true,
  body: {
    razorpayOrderId: response.razorpay_order_id,
    razorpayPaymentId: response.razorpay_payment_id,
    razorpaySignature: response.razorpay_signature,
    verificationToken,
    delivery,
  },
})

export const cancelPayment = razorpayOrderId => request('/payments/cancel', {
  method: 'POST', body: { razorpayOrderId },
})

export const failPayment = razorpayOrderId => request('/payments/failure', {
  method: 'POST', body: { razorpayOrderId },
})
