import { useEffect, useRef, useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { ArrowLeft, ArrowRight, LockKeyhole, ShieldCheck } from 'lucide-react'
import { Breadcrumb } from '../components/Storefront.jsx'
import { useStore } from '../context/StoreContext.jsx'
import { getProfile } from '../services/profileService.js'
import { createPaymentOrder, getRecoverablePaymentAttempts, recoverPayment, recoverPaymentAttempt, verifyPayment } from '../services/paymentService.js'
import { validateCoupon } from '../services/storeFeatureService.js'
import { money } from '../utils/format.js'
import './checkout.css'
import './payment-success.css'

let razorpayLoadPromise
const PENDING_PAYMENT_STORAGE_KEY = 'shringara-pending-payment-verification'
const CHECKOUT_IDEMPOTENCY_KEY = 'shringara-checkout-idempotency'
const readPendingPayment = () => {
  try {
    const raw = sessionStorage.getItem(PENDING_PAYMENT_STORAGE_KEY)
    if (!raw) return null
    const value = JSON.parse(raw)
    const orderId = value?.orderId || value?.response?.razorpay_order_id || value?.order?.razorpayOrderId
    const paymentAttemptId = Number(value?.paymentAttemptId) || null
    return (orderId || paymentAttemptId) ? { paymentAttemptId, orderId, order: value.order || null, delivery: value.delivery || null, status: value.status || 'PENDING' } : null
  } catch { return null }
}
const savePendingPayment = value => {
  try {
    const safeOrder = value.order ? { ...value.order, verificationToken: undefined } : null
    sessionStorage.setItem(PENDING_PAYMENT_STORAGE_KEY, JSON.stringify({
      orderId: value.orderId || value.order?.razorpayOrderId || value.response?.razorpay_order_id,
      paymentAttemptId: value.paymentAttemptId || null,
      order: safeOrder,
      delivery: value.delivery,
      status: value.status || 'PENDING',
    }))
  } catch { /* In-memory retry remains available for this page. */ }
}
const clearPendingPayment = () => {
  try { sessionStorage.removeItem(PENDING_PAYMENT_STORAGE_KEY) } catch { /* No persisted recovery state to clear. */ }
}
const checkoutFingerprint = (cart, couponCode) => JSON.stringify({
  items: cart.map(item => [Number(item.id), Number(item.quantity)]).sort((a, b) => a[0] - b[0]),
  couponCode: couponCode || null,
})
const getCheckoutIdempotencyKey = (cart, couponCode) => {
  const fingerprint = checkoutFingerprint(cart, couponCode)
  try {
    const existing = JSON.parse(sessionStorage.getItem(CHECKOUT_IDEMPOTENCY_KEY) || 'null')
    if (existing?.fingerprint === fingerprint && existing?.key) return existing.key
    const key = crypto.randomUUID().replaceAll('-', '')
    sessionStorage.setItem(CHECKOUT_IDEMPOTENCY_KEY, JSON.stringify({ fingerprint, key }))
    return key
  } catch { return crypto.randomUUID().replaceAll('-', '') }
}
const clearCheckoutIdempotencyKey = () => {
  try { sessionStorage.removeItem(CHECKOUT_IDEMPOTENCY_KEY) } catch { /* No retry key to clear. */ }
}
const loadRazorpay = () => {
  if (window.Razorpay) return Promise.resolve(true)
  if (razorpayLoadPromise) return razorpayLoadPromise
  razorpayLoadPromise = new Promise(resolve => {
    let settled = false
    let timeout
    const finish = loaded => {
      if (settled) return
      settled = true
      clearTimeout(timeout)
      resolve(loaded && Boolean(window.Razorpay))
    }
    const existing = document.querySelector('script[data-razorpay-checkout]')
    const script = existing || document.createElement('script')
    timeout = setTimeout(() => finish(false), 15000)
    script.addEventListener('load', () => finish(true), { once: true })
    script.addEventListener('error', () => finish(false), { once: true })
    if (!existing) {
      script.src = 'https://checkout.razorpay.com/v1/checkout.js'
      script.async = true
      script.dataset.razorpayCheckout = 'true'
      document.body.appendChild(script)
    }
  }).finally(() => { if (!window.Razorpay) razorpayLoadPromise = null })
  return razorpayLoadPromise
}

const paymentStartErrorMessage = error => {
  if (error?.code === 'CHECKOUT_SDK_UNAVAILABLE') return 'Payment checkout could not be loaded. Please check your internet connection and try again.'
  if (error?.status === 0) return 'Unable to connect to the payment server. Please make sure the server is running and try again.'
  if (error?.status === 401 || error?.code === 'AUTHENTICATION_REQUIRED') return 'Your session has expired. Please log in again.'
  if (['CART_EMPTY', 'CART_INVALID', 'CART_CHANGED'].includes(error?.code)) return 'Your cart has changed. Please review your cart and try again.'
  if (error?.code === 'INSUFFICIENT_STOCK') return 'One or more products are no longer available. Please update your cart.'
  if (error?.code === 'PAYMENT_ORDER_PENDING') return 'The existing payment order is still being checked. Do not pay again; retry this checkout in a moment.'
  if (error?.code === 'PAYMENT_RECORD_UNAVAILABLE') return 'We could not save this checkout attempt. Do not open a payment window; retry safely in a moment.'
  if (error?.code === 'PAYMENT_CONFIGURATION_MISSING') return 'Razorpay TEST credentials are not configured on the backend yet.'
  if (error?.code === 'CHECKOUT_OPEN_FAILED') return 'Payment checkout could not be opened. Please try again.'
  return 'We could not create the payment order. Please try again.'
}

const verificationErrorMessage = error => {
  if (error?.status === 0) return 'Unable to connect to the payment server. Do not pay again; retry payment verification when the connection returns.'
  if (error?.code === 'PAYMENT_ATTEMPT_EXPIRED') return 'This payment verification authorization expired. Do not pay again; sign in and contact support to recover this payment.'
  if (error?.code === 'PAYMENT_ALREADY_CAPTURED') return 'This checkout attempt already has a captured payment. Do not pay again; check My Orders or contact support.'
  if (error?.code === 'PAYMENT_ATTEMPT_FINALIZED') return 'This payment attempt has finished. Your cart is safe; start a new checkout attempt if you still need to pay.'
  if (error?.code === 'PAYMENT_FAILED') return 'Razorpay confirmed that this payment failed. Your cart is safe; you can start a new payment attempt.'
  if (error?.code === 'PAYMENT_CANCELLED') return 'Razorpay confirmed that this payment was cancelled. Your cart is safe.'
  if (error?.code === 'PAYMENT_PARTIALLY_REFUNDED' || error?.code === 'PAYMENT_REFUNDED') return 'Razorpay reports a refund on this payment. Do not pay again; support must review it before an order can be finalized.'
  if (['PAYMENT_NOT_CAPTURED', 'PAYMENT_STATUS_UNAVAILABLE', 'PAYMENT_ORDER_PENDING', 'PAYMENT_ALREADY_CAPTURED'].includes(error?.code)) return 'Payment status is still being checked. Please do not pay again; retry verification in a moment.'
  return 'Payment could not be verified. Please do not retry payment; retry verification or contact support.'
}

const formatPaidAmount = (amountPaise, currency) => new Intl.NumberFormat('en-IN', {
  style: 'currency', currency, maximumFractionDigits: 2,
}).format(amountPaise / 100)

const formatPaymentDate = value => new Intl.DateTimeFormat(undefined, {
  dateStyle: 'medium', timeStyle: 'short',
}).format(new Date(value))

function CheckoutShippingForm({ details, formRef, onChange }) {
  return <form ref={formRef} className="checkout-shipping" aria-label="Delivery address" onSubmit={event => event.preventDefault()}>
    <div className="checkout-shipping-heading"><span className="eyebrow">DELIVERY DETAILS</span><h2>Where should we send it?</h2><p>Your address is saved with this order.</p></div>
    <label className="checkout-field"><span className="checkout-field-label">Full name</span><input name="recipientName" autoComplete="name" maxLength="150" placeholder="Name on delivery" required value={details.recipientName} onChange={onChange}/></label>
    <label className="checkout-field"><span className="checkout-field-label">Phone number</span><input name="phone" type="tel" autoComplete="tel" pattern="[0-9+() -]{7,32}" maxLength="32" placeholder="For delivery updates" required value={details.phone} onChange={onChange}/></label>
    <label className="checkout-field checkout-field-wide"><span className="checkout-field-label">Address line 1</span><input name="addressLine1" autoComplete="address-line1" maxLength="255" placeholder="House number, street, area" required value={details.addressLine1} onChange={onChange}/></label>
    <label className="checkout-field checkout-field-wide"><span className="checkout-field-label">Address line 2 <span className="checkout-optional">OPTIONAL</span></span><input name="addressLine2" autoComplete="address-line2" maxLength="255" placeholder="Apartment, floor, landmark" value={details.addressLine2} onChange={onChange}/></label>
    <div className="checkout-shipping-grid"><label className="checkout-field"><span className="checkout-field-label">City</span><input name="city" autoComplete="address-level2" maxLength="100" placeholder="Your city" required value={details.city} onChange={onChange}/></label><label className="checkout-field"><span className="checkout-field-label">State / region <span className="checkout-optional">OPTIONAL</span></span><input name="region" autoComplete="address-level1" maxLength="100" placeholder="Your state" value={details.region} onChange={onChange}/></label><label className="checkout-field"><span className="checkout-field-label">Postal code</span><input name="postalCode" autoComplete="postal-code" maxLength="32" placeholder="PIN code" required value={details.postalCode} onChange={onChange}/></label><label className="checkout-field"><span className="checkout-field-label">Country</span><input className="checkout-country-input" value="India" readOnly aria-label="Country"/><input name="countryCode" type="hidden" value={details.countryCode}/></label></div>
  </form>
}

function OrderSuccess({ order, payment }) {
  const date = value => value && !Number.isNaN(new Date(value).getTime()) ? formatPaymentDate(value) : 'Unavailable'
  const amount = value => value != null ? formatPaidAmount(Number(value) * 100, order.currency || payment.currency || 'INR') : 'Unavailable'
  const items = Array.isArray(order.items) ? order.items : []
  const status = order.status || 'Unavailable'
  const itemCount = order.itemCount ?? items.length
  const delivery = order.deliveryAmount == null ? 'Unavailable' : Number(order.deliveryAmount) ? amount(order.deliveryAmount) : 'Complimentary'
  return <main className="checkout-page section-pad order-success-page">
    <Breadcrumb items={[{ label: 'Order placed' }]}/>
    <div className="order-success">
      <header className="success-hero" aria-labelledby="success-title">
        <span className="checkout-success-icon" aria-hidden="true"><ShieldCheck size={28}/></span>
        <span className="eyebrow">ORDER PLACED SUCCESSFULLY</span>
        <h1 id="success-title">Thank you for your <em>order.</em></h1>
        <p>Your payment was verified and your order is safely saved with Shringara Interiors.</p>
        <div className="success-reference"><span>Order <strong>#{order.orderId ?? 'Unavailable'}</strong></span><span className="success-divider" aria-hidden="true"/><span className="success-payment-status"><ShieldCheck size={15} aria-hidden="true"/> Payment Successful</span></div>
      </header>

      <section className="success-card success-items" aria-labelledby="success-items-title">
        <div className="success-card-heading"><div><span className="eyebrow">THOUGHTFULLY CHOSEN</span><h2 id="success-items-title">Your order</h2></div><span className="success-item-count">{itemCount} {Number(itemCount) === 1 ? 'piece' : 'pieces'}</span></div>
        {items.length ? <div className="success-item-list">{items.map((item, index) => {
          const lineTotal = item.itemTotal ?? (item.unitPrice != null && item.quantity != null ? Number(item.unitPrice) * Number(item.quantity) : null)
          return <article className="success-item" key={`${item.productId ?? item.sku ?? item.productName}-${index}`}>
            <img src={item.imageUrl || '/product-placeholder.svg'} alt={item.productName || 'Ordered product'} loading="lazy" onError={event => { event.currentTarget.src = '/product-placeholder.svg' }}/>
            <div className="success-item-info"><span className="product-category">{item.category || 'SHRINGARA INTERIORS'}</span><h3>{item.productName || 'Product details unavailable'}</h3><p>Qty {item.quantity ?? '—'} <span aria-hidden="true">·</span> {item.unitPrice != null ? amount(item.unitPrice) : 'Price unavailable'} each</p></div>
            <strong className="success-item-total">{lineTotal != null ? amount(lineTotal) : 'Unavailable'}</strong>
          </article>
        })}</div> : <p className="success-items-fallback">Product details are unavailable. Your order has been saved successfully.</p>}
        <dl className="success-totals"><div><dt>Subtotal</dt><dd>{amount(order.subtotal)}</dd></div><div><dt>Delivery</dt><dd>{delivery}</dd></div>{Number(order.discountAmount) > 0 ? <div><dt>Discount</dt><dd>−{amount(order.discountAmount)}</dd></div> : null}{Number(order.taxAmount) > 0 ? <div><dt>Tax</dt><dd>{amount(order.taxAmount)}</dd></div> : null}<div className="success-total-paid"><dt>Total paid</dt><dd>{payment.amount != null ? formatPaidAmount(payment.amount, payment.currency || order.currency || 'INR') : amount(order.totalAmount)}</dd></div></dl>
      </section>

      <div className="success-detail-grid">
        <section className="success-card success-information" aria-labelledby="order-info-title"><div className="success-card-heading"><div><span className="eyebrow">THE DETAILS</span><h2 id="order-info-title">Order information</h2></div></div><dl className="success-data-list"><div><dt>Order ID</dt><dd>#{order.orderId ?? 'Unavailable'}</dd></div><div><dt>Order status</dt><dd><span className="success-order-status">{status}</span></dd></div><div><dt>Items</dt><dd>{itemCount}</dd></div><div><dt>Placed on</dt><dd>{date(order.orderDate)}</dd></div><div><dt>Estimated delivery</dt><dd>{order.estimatedDeliveryStart && order.estimatedDeliveryEnd ? `${date(order.estimatedDeliveryStart)} – ${date(order.estimatedDeliveryEnd)}` : 'Estimate unavailable'}</dd></div></dl></section>
        <section className="success-card success-payment" aria-labelledby="payment-info-title"><div className="success-card-heading"><div><span className="eyebrow">SECURE CHECKOUT</span><h2 id="payment-info-title">Payment information</h2></div><span className="payment-receipt-mark"><ShieldCheck size={15} aria-hidden="true"/> VERIFIED</span></div><dl className="success-data-list"><div><dt>Razorpay Payment ID</dt><dd className="success-id">{payment.paymentId || 'Unavailable'}</dd></div><div><dt>Razorpay Order ID</dt><dd className="success-id">{payment.orderId || 'Unavailable'}</dd></div><div><dt>Payment date/time</dt><dd>{date(payment.paidAt)}</dd></div><div><dt>Payment status</dt><dd><span className="success-payment-status"><ShieldCheck size={14} aria-hidden="true"/>{payment.status || order.paymentStatus || 'SUCCESS'}</span></dd></div></dl></section>
      </div>
      <footer className="order-success-actions"><p>We’re glad you found something for your home.</p><div><Link to="/orders" className="button button-dark">VIEW MY ORDERS <ArrowRight size={16} aria-hidden="true"/></Link><Link to="/shop" className="button button-outline">CONTINUE SHOPPING</Link></div></footer>
    </div>
  </main>
}

export default function CheckoutPage() {
  const { cart, subtotal, shipping, total, clearCart } = useStore()
  const navigate = useNavigate()
  const [profile, setProfile] = useState(null)
  const [quote, setQuote] = useState(() => readPendingPayment()?.order || null)
  const [couponInput,setCouponInput]=useState('')
  const [couponCode,setCouponCode]=useState('')
  const [couponQuote,setCouponQuote]=useState(null)
  const [couponBusy,setCouponBusy]=useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [complete, setComplete] = useState(false)
  const [verifiedPayment, setVerifiedPayment] = useState(null)
  const [placedOrder, setPlacedOrder] = useState(null)
  const [pendingVerification, setPendingVerification] = useState(() => readPendingPayment())
  const [recoverableAttempts, setRecoverableAttempts] = useState([])
  const [recoverableCheckComplete, setRecoverableCheckComplete] = useState(() => Boolean(readPendingPayment()))
  const [recoverableCheckFailed, setRecoverableCheckFailed] = useState(false)
  const [shippingDetails, setShippingDetails] = useState(() => readPendingPayment()?.delivery || { recipientName: '', phone: '', addressLine1: '', addressLine2: '', city: '', region: '', postalCode: '', countryCode: 'IN' })
  const shippingFormRef = useRef(null)
  const activeOrderId = useRef(null)
  const recoveryMode = useRef(Boolean(readPendingPayment()))
  const verificationStarted = useRef(false)
  const checkoutLock = useRef(false)

  async function loadRecoveryCandidates(isActive = () => true) {
    setRecoverableCheckComplete(false)
    setRecoverableCheckFailed(false)
    try {
      const attempts = await getRecoverablePaymentAttempts()
      if (!isActive()) return
      const rows = Array.isArray(attempts) ? attempts : []
      setRecoverableAttempts(rows)
      if (!recoveryMode.current && rows.length) {
        const attempt = rows[0]
        const pending = { paymentAttemptId: attempt.paymentAttemptId, orderId: attempt.razorpayOrderId || null,
          order: null, delivery: null, status: attempt.status || 'PENDING' }
        recoveryMode.current = true
        setPendingVerification(pending)
        savePendingPayment(pending)
        const refundNeedsReview = ['REFUNDED', 'PARTIALLY_REFUNDED'].includes(pending.status)
        setNotice(refundNeedsReview
          ? 'A refund was reported for an earlier payment attempt. Do not pay again; contact support for a manual review.'
          : 'We found an unresolved payment attempt for your account. Review your delivery details and check its status; do not pay again.')
      }
      setRecoverableCheckComplete(true)
    } catch (err) {
      if (!isActive()) return
      setRecoverableCheckFailed(true)
      if (err?.status === 401) navigate('/login', { state: { from: { pathname: '/checkout' } } })
      else setError('We could not check for an earlier payment attempt. Do not pay again until the check succeeds.')
    }
  }

  useEffect(() => {
    if (recoveryMode.current) return undefined
    let current = true
    getProfile().then(async value => {
      if (!current) return
      setProfile(value)
      setShippingDetails(previous => ({ ...previous, recipientName: previous.recipientName || value.name || '' }))
      await loadRecoveryCandidates(() => current)
    }).catch(err => {
      if (current && err.status === 401) navigate('/login', { replace: true })
      else if (current) {
        setRecoverableCheckFailed(true)
        setError('We could not confirm your account. Please sign in again.')
      }
    })
    return () => { current = false }
  }, [navigate])

  const applyCoupon=async event=>{event.preventDefault();if(!couponInput.trim())return;setCouponBusy(true);setError('');setNotice('');try{const result=await validateCoupon(couponInput.trim(),cart);setCouponCode(result.code);setCouponQuote(result);setQuote(null);setNotice(`Coupon ${result.code} applied.`)}catch(failure){setCouponCode('');setCouponQuote(null);setError(failure.message||'This coupon could not be applied.')}finally{setCouponBusy(false)}}
  const removeCoupon=()=>{setCouponCode('');setCouponQuote(null);setCouponInput('');setQuote(null);setNotice('Coupon removed.')}

  if (!cart.length && !complete) return <Navigate to="/cart" replace/>

  const finishSuccessfulOrder = (result, pending) => {
    if (!result.order) {
      setNotice(result.message || 'Payment was captured. We are finishing your order; do not pay again.')
      const pendingState = { paymentAttemptId: pending.paymentAttemptId || null, orderId: pending.orderId || pending.order?.razorpayOrderId, order: pending.order || null, delivery: pending.delivery, status: 'RECOVERY_REQUIRED' }
      setPendingVerification(pendingState)
      savePendingPayment(pendingState)
      recoveryMode.current = true
      return
    }
    const savedPayment = result.order.payment
    setVerifiedPayment({
      status: savedPayment?.status || result.order.paymentStatus || result.status,
      amount: Math.round(Number(savedPayment?.amountPaid ?? result.order.totalAmount) * 100),
      currency: savedPayment?.currency || result.order.currency || 'INR',
      paymentId: savedPayment?.paymentId || result.razorpayPaymentId,
      orderId: savedPayment?.razorpayOrderId || pending.orderId || pending.response?.razorpay_order_id,
      paidAt: savedPayment?.paidAt || result.order.orderDate,
    })
    setPlacedOrder(result.order)
    setPendingVerification(null)
    clearPendingPayment()
    clearCheckoutIdempotencyKey()
    clearCart()
    setComplete(true)
    setQuote(null)
    setError('')
    activeOrderId.current = null
    navigate(`/orders/${result.order.orderId}`, { replace: true })
  }

  const applyPaymentResult = (result, pending) => {
    setError('')
    if (result.status === 'SUCCESS') {
      finishSuccessfulOrder(result, pending)
      return
    }
    if (result.status === 'REFUNDED' || result.status === 'PARTIALLY_REFUNDED') {
      const pendingState = { paymentAttemptId: pending.paymentAttemptId || null,
        orderId: pending.orderId || pending.order?.razorpayOrderId || pending.response?.razorpay_order_id,
        order: pending.order || null, delivery: pending.delivery, status: result.status }
      setPendingVerification(pendingState)
      savePendingPayment(pendingState)
      setNotice(result.message || 'A refund was reported for this payment. Do not pay again; contact support for a manual review.')
      recoveryMode.current = true
      return
    }
    if (result.status === 'FAILED' || result.status === 'CANCELLED') {
      setPendingVerification(null)
      clearPendingPayment()
      clearCheckoutIdempotencyKey()
      setError('')
      setNotice(result.message || (result.status === 'CANCELLED' ? 'Payment was cancelled. Your cart is safe.' : 'Payment failed. Your cart is safe.'))
      recoveryMode.current = false
      activeOrderId.current = null
      if (pending.paymentAttemptId) setRecoverableAttempts(previous => previous.filter(attempt => attempt.paymentAttemptId !== pending.paymentAttemptId))
      return
    }
    const pendingState = { paymentAttemptId: pending.paymentAttemptId || null, orderId: pending.orderId || pending.order?.razorpayOrderId || pending.response?.razorpay_order_id,
      order: pending.order || null, delivery: pending.delivery, status: result.status || 'PENDING' }
    setPendingVerification(pendingState)
    savePendingPayment(pendingState)
    setNotice(result.message || 'Payment is still being verified. Please do not pay again.')
    recoveryMode.current = true
  }

  const placeOrderAfterVerification = async (pending, paymentResponse = null) => {
    const result = paymentResponse && pending.order?.verificationToken
      ? await verifyPayment(paymentResponse, pending.order.verificationToken, pending.delivery)
      : pending.paymentAttemptId && !pending.orderId
        ? await recoverPaymentAttempt(pending.paymentAttemptId, pending.delivery)
        : await recoverPayment(pending.orderId || pending.order?.razorpayOrderId, pending.delivery)
    applyPaymentResult(result, pending)
  }

  const retryPaymentVerification = async () => {
    if (!pendingVerification || checkoutLock.current) return
    checkoutLock.current = true
    setBusy(true)
    setError('')
    try {
      if (!shippingFormRef.current?.reportValidity()) return
      const pending = { ...pendingVerification, delivery: { ...shippingDetails } }
      setPendingVerification(pending)
      savePendingPayment(pending)
      await placeOrderAfterVerification(pending)
    } catch (err) {
      if (err?.status === 401) {
        navigate('/login', { state: { from: { pathname: '/checkout' } } })
        return
      }
      setError(verificationErrorMessage(err))
    } finally {
      checkoutLock.current = false
      setBusy(false)
    }
  }

  const checkout = async () => {
    if (checkoutLock.current) return
      if (pendingVerification) return
    if (!shippingFormRef.current?.reportValidity()) return
    checkoutLock.current = true
    setError('')
    setNotice('')
    setBusy(true)
    try {
      const loaded = await loadRazorpay()
      if (!loaded || !window.Razorpay) { const error = new Error('Payment checkout could not be loaded.'); error.code = 'CHECKOUT_SDK_UNAVAILABLE'; throw error }
      const idempotencyKey = getCheckoutIdempotencyKey(cart, couponCode)
      const order = await createPaymentOrder(cart,couponCode,idempotencyKey)
      if (!order.keyId?.startsWith('rzp_test_')) throw new Error('Payment is available in test mode only, but the server did not return a test key.')
      if (!order.razorpayOrderId || !order.verificationToken || !Number.isSafeInteger(order.amount) || order.amount <= 0 || order.currency !== 'INR') {
        throw new Error('The server returned an invalid payment order. Please try again.')
      }
      setQuote(order)
      activeOrderId.current = order.razorpayOrderId
      const checkoutAttempt = { orderId: order.razorpayOrderId, order, delivery: { ...shippingDetails } }
      savePendingPayment(checkoutAttempt)
      verificationStarted.current = false
      const checkoutWindow = new window.Razorpay({
        key: order.keyId,
        amount: order.amount,
        currency: order.currency,
        name: 'Shringara Interiors',
        description: 'Your considered home edit',
        order_id: order.razorpayOrderId,
        prefill: { name: profile?.name || '', email: profile?.email || '' },
        theme: { color: '#70415e' },
        modal: { ondismiss: async () => {
          if (verificationStarted.current) return
          setBusy(true)
          checkoutLock.current = true
          const pending = { orderId: order.razorpayOrderId, order, delivery: { ...shippingDetails } }
          savePendingPayment(pending)
          try {
            const result = await recoverPayment(order.razorpayOrderId, pending.delivery)
            applyPaymentResult(result, pending)
          } catch (err) {
            setPendingVerification({ orderId: pending.orderId, order: pending.order, delivery: pending.delivery, status: 'PENDING' })
            setError(verificationErrorMessage(err))
            if (err?.status === 401) navigate('/login', { state: { from: { pathname: '/checkout' } } })
          } finally {
            checkoutLock.current = false
            setBusy(false)
          }
        } },
        handler: async response => {
          verificationStarted.current = true
          if (!response?.razorpay_order_id || !response?.razorpay_payment_id || !response?.razorpay_signature) {
            setBusy(false)
            checkoutLock.current = false
            setError('The payment response was incomplete and could not be verified.')
            return
          }
          const pending = { orderId: order.razorpayOrderId, response, order, delivery: { ...shippingDetails } }
          savePendingPayment(pending)
          recoveryMode.current = true
          setPendingVerification(pending)
          try {
            await placeOrderAfterVerification(pending, response)
          } catch (err) {
            setPendingVerification({ orderId: pending.orderId, order: pending.order, delivery: pending.delivery, status: 'PENDING' })
            savePendingPayment(pending)
            setError(verificationErrorMessage(err))
          } finally { setBusy(false) }
          checkoutLock.current = false
        },
      })
      checkoutWindow.on('payment.failed', () => {
        setNotice('Razorpay reported a failed attempt. Close checkout to confirm the final status; do not pay again yet.')
      })
      checkoutWindow.open()
    } catch (err) {
      if (err?.code === 'PAYMENT_ATTEMPT_FINALIZED') {
        clearCheckoutIdempotencyKey()
        setNotice(err.message)
        setError('')
      } else if (err?.code === 'PAYMENT_ALREADY_CAPTURED') {
        setError(verificationErrorMessage(err))
      } else setError(err?.status===400||err?.status===409?err.message:paymentStartErrorMessage(err))
      activeOrderId.current = null
      checkoutLock.current = false
      setBusy(false)
    }
  }

  const updateShipping = event => {
    const delivery = { ...shippingDetails, [event.target.name]: event.target.value }
    setShippingDetails(delivery)
    if (pendingVerification) {
      const pending = { ...pendingVerification, delivery }
      setPendingVerification(pending)
      savePendingPayment(pending)
    }
  }

  const selectRecoverableAttempt = attempt => {
    const pending = { paymentAttemptId: attempt.paymentAttemptId, orderId: attempt.razorpayOrderId || null,
      order: null, delivery: shippingDetails, status: attempt.status || 'PENDING' }
    recoveryMode.current = true
    setPendingVerification(pending)
    savePendingPayment(pending)
    const refundNeedsReview = ['REFUNDED', 'PARTIALLY_REFUNDED'].includes(pending.status)
    setNotice(refundNeedsReview
      ? 'A refund was reported for this payment attempt. Do not pay again; contact support for a manual review.'
      : 'This payment attempt will be checked with Razorpay. Do not pay again while its status is unresolved.')
  }

  if (complete && placedOrder && verifiedPayment) return <OrderSuccess order={placedOrder} payment={verifiedPayment}/>
  const refundNeedsReview = pendingVerification && ['REFUNDED', 'PARTIALLY_REFUNDED'].includes(pendingVerification.status)

  return <main className="checkout-page section-pad"><Breadcrumb items={[{label:'Your bag',to:'/cart'},{label:'Checkout'}]}/><div className="checkout-heading"><span className="eyebrow">A GOOD THING IS CLOSE</span><h1>Almost <em>yours.</em></h1><p>Review your pieces, then pay securely in Razorpay test mode.</p></div><div className="checkout-layout"><section className="checkout-card checkout-items"><div className="checkout-card-heading"><div><span className="eyebrow">YOUR SELECTION</span><h2>{cart.length} {cart.length === 1 ? 'piece' : 'pieces'}</h2></div><Link to="/cart" aria-label="Edit cart"><ArrowLeft size={16}/> EDIT BAG</Link></div>{cart.map(item => <article className="checkout-item" key={item.id}><img src={item.images?.[0] || '/product-placeholder.svg'} alt=""/><div><span className="product-category">{item.category}</span><h3>{item.name}</h3><p>Quantity {item.quantity}</p></div><strong>{money(Number(item.price) * Number(item.quantity))}</strong></article>)}<div className="checkout-account"><span className="checkout-account-icon"><LockKeyhole size={16}/></span><div><span className="eyebrow">PAYING AS</span><p>{profile?.email || 'Payment verification in progress'}</p></div></div><CheckoutShippingForm details={shippingDetails} formRef={shippingFormRef} onChange={updateShipping}/></section><aside className="checkout-card checkout-summary"><form className="checkout-coupon-form" onSubmit={couponCode?event=>event.preventDefault():applyCoupon}><label htmlFor="checkout-coupon">Coupon code</label>{couponCode&&couponQuote?<div className="checkout-coupon-applied"><strong>{couponCode}</strong><span>Saved {money(couponQuote.discount/100)}</span><button type="button" onClick={removeCoupon}>Remove</button></div>:<div><input id="checkout-coupon" value={couponInput} onChange={event=>setCouponInput(event.target.value.toUpperCase())} maxLength={40} placeholder="Enter a coupon code"/><button className="button button-outline" type="submit" disabled={couponBusy||!couponInput.trim()}>{couponBusy?'CHECKING…':'APPLY'}</button></div>}</form><span className="eyebrow">THE LITTLE DETAILS</span><h2>Order summary</h2><div className="checkout-summary-row"><span>Subtotal</span><span>{(quote||couponQuote)?money((quote||couponQuote).subtotal/100):money(subtotal)}</span></div><div className="checkout-summary-row"><span>Delivery</span><span>{((quote||couponQuote)?(quote||couponQuote).delivery:shipping*100)?money(((quote||couponQuote)?(quote||couponQuote).delivery:shipping*100)/100):'Complimentary'}</span></div>{(quote||couponQuote)?.discount>0&&<div className="checkout-summary-row checkout-summary-discount"><span>Coupon {couponCode}</span><span>−{money((quote||couponQuote).discount/100)}</span></div>}<div className="checkout-summary-row checkout-summary-total"><span>Total</span><strong>{(quote||couponQuote)?money((quote||couponQuote).amount/100):money(total)}</strong></div>{recoverableAttempts.length > 0 && <section className="checkout-recoverable-attempts" aria-label="Your unresolved payment attempts"><span className="eyebrow">PAYMENT ATTEMPTS TO REVIEW</span>{recoverableAttempts.map(attempt => <button type="button" key={attempt.paymentAttemptId} aria-pressed={pendingVerification?.paymentAttemptId === attempt.paymentAttemptId} onClick={() => selectRecoverableAttempt(attempt)}>Attempt {attempt.paymentAttemptId} · {attempt.status} · {money(Number(attempt.amount))}</button>)}</section>}<p className="checkout-summary-note">The backend checks current product prices and stock before opening Razorpay. No card details are stored by Shringara.</p>{error&&<p className="checkout-error" role="alert">{error}</p>}{notice&&<p className="checkout-notice" role="status">{notice}</p>}{recoverableCheckFailed && <button className="button button-outline button-full" type="button" onClick={() => loadRecoveryCandidates()} disabled={busy}>RETRY EARLIER PAYMENT CHECK</button>}{pendingVerification ? <><p className="checkout-notice" role="status">{refundNeedsReview ? 'A refund was reported for this payment. Do not pay again; contact support for manual review.' : 'A payment attempt is unresolved. We are checking Razorpay and the order record. Please do not pay again.'}</p>{refundNeedsReview ? null : <button className="button button-dark button-full" onClick={retryPaymentVerification} disabled={busy || !recoverableCheckComplete}>{busy ? 'CHECKING PAYMENT…' : pendingVerification.status === 'RECOVERY_REQUIRED' ? 'RETRY ORDER RECOVERY' : 'RETRY PAYMENT VERIFICATION'} <ArrowRight size={16}/></button>}</> : <button className="button button-dark button-full" onClick={checkout} disabled={busy || !profile || !recoverableCheckComplete || recoverableAttempts.length > 0}>{busy ? 'STARTING SECURE CHECKOUT…' : 'PAY NOW'} <ArrowRight size={16}/></button>}<div className="checkout-security"><ShieldCheck size={15}/> Razorpay Checkout · TEST MODE</div></aside></div></main>
}
