import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { ArrowLeft, ArrowRight, CalendarDays, Check, Circle, Clock3, MapPin, PackageCheck, ShieldCheck, Truck } from 'lucide-react'
import { Breadcrumb } from '../components/Storefront.jsx'
import { getOrder, getOrders } from '../services/orderService.js'
import { request } from '../services/api.js'
import './orders.css'

const stages = ['PLACED', 'CONFIRMED', 'PROCESSING', 'SHIPPED', 'OUT_FOR_DELIVERY', 'DELIVERED']
const stageLabels = ['Order placed', 'Confirmed', 'Being prepared', 'Shipped', 'Out for delivery', 'Delivered']
const currency = (value, code = 'INR') => new Intl.NumberFormat('en-IN', {
  style: 'currency', currency: code, minimumFractionDigits: 0, maximumFractionDigits: 2,
}).format(Number(value) || 0)
const dateTime = value => value ? new Intl.DateTimeFormat('en-IN', {
  day: '2-digit', month: 'long', year: 'numeric', hour: 'numeric', minute: '2-digit',
}).format(new Date(value)) : 'Date unavailable'
const dateRange = (start, end) => {
  if (!start || !end) return 'Delivery estimate unavailable'
  const opts = { day: 'numeric', month: 'short' }
  const from = new Intl.DateTimeFormat('en-IN', opts).format(new Date(start))
  const to = new Intl.DateTimeFormat('en-IN', { ...opts, year: 'numeric' }).format(new Date(end))
  return `${from} – ${to}`
}
const statusLabel = status => status === 'OUT_FOR_DELIVERY' ? 'OUT FOR DELIVERY' : status === 'PENDING' ? 'PLACED' : status || 'PLACED'
const countryName = code => {
  try { return new Intl.DisplayNames(['en'], { type: 'region' }).of(code) || code } catch { return code }
}

function OrderPageFrame({ children, detail = false }) {
  return <main className="orders-page section-pad"><Breadcrumb items={[{ label: detail ? 'Order details' : 'My orders' }]} />{children}</main>
}

function StatusTimeline({ status }) {
  const normalized = status === 'PENDING' ? 'PLACED' : status
  const activeIndex = stages.indexOf(normalized)
  return <section className={`order-panel order-timeline-panel ${normalized === 'CANCELLED' ? 'is-cancelled' : ''}`} aria-label="Order progress">
    <div className="order-panel-heading"><div><span className="eyebrow">YOUR ORDER JOURNEY</span><h2>Made with care, on its way.</h2></div><span className={`order-status ${normalized === 'CANCELLED' ? 'order-status-cancelled' : ''}`}>{statusLabel(normalized)}</span></div>
    {normalized === 'CANCELLED' ? <p className="timeline-cancelled">This order was cancelled. The progress stages below show the journey available for placed orders.</p> : null}
    <ol className="order-timeline">{stages.map((stage, index) => {
      const complete = activeIndex >= 0 && index < activeIndex
      const current = index === activeIndex
      return <li className={`timeline-step ${complete ? 'is-complete' : ''} ${current ? 'is-current' : ''}`} key={stage} aria-current={current ? 'step' : undefined}>
        <span className="timeline-marker">{complete ? <Check size={13} strokeWidth={2.5} /> : <Circle size={9} fill="currentColor" />}</span>
        <span className="timeline-label">{stageLabels[index]}</span>
      </li>
    })}</ol>
  </section>
}

function OrderItemRow({ item, currencyCode }) {
  return <article className="order-product-row">
    <div className="order-product-image"><img src={item.imageUrl || '/product-placeholder.svg'} alt={item.productName} loading="lazy" onError={event => { event.currentTarget.src = '/product-placeholder.svg' }} /></div>
    <div className="order-product-info"><span className="product-category">{item.category || 'SHRINGARA INTERIORS'}</span><h3>{item.productName}</h3><p>SKU: {item.sku}</p><div className="order-unit-price">{currency(item.unitPrice, currencyCode)} <span>× {item.quantity}</span></div></div>
    <strong className="order-product-total">{currency(item.itemTotal, currencyCode)}</strong>
  </article>
}

function DeliveryAddress({ address }) {
  if (!address) return <section className="order-panel"><span className="eyebrow">DELIVERY ADDRESS</span><p>Address details are unavailable for this order.</p></section>
  return <section className="order-panel order-address-panel"><div className="order-panel-title"><span className="order-panel-icon"><MapPin size={17} /></span><div><span className="eyebrow">DELIVERY ADDRESS</span><h2>Saved for this order</h2></div></div><address><strong>{address.recipientName}</strong><span>{address.addressLine1}</span>{address.addressLine2 ? <span>{address.addressLine2}</span> : null}<span>{[address.city, address.region].filter(Boolean).join(', ')}</span><span>{address.postalCode}</span><span>{countryName(address.countryCode)}</span></address><div className="address-phone"><span>Phone</span><strong>{address.phone}</strong></div></section>
}

function PaymentPanel({ payment, currencyCode }) {
  return <section className="order-panel order-payment-panel"><div className="order-panel-title"><span className="order-panel-icon"><ShieldCheck size={17} /></span><div><span className="eyebrow">PAYMENT</span><h2>Securely verified</h2></div></div>
    {payment ? <dl className="order-data-list"><div><dt>Payment method</dt><dd>{payment.method || 'Razorpay'}</dd></div><div><dt>Payment status</dt><dd><span className="payment-success-status">{payment.status}</span></dd></div><div><dt>Payment ID</dt><dd className="reference-value">{payment.paymentId || 'Unavailable'}</dd></div><div><dt>Razorpay Order ID</dt><dd className="reference-value">{payment.razorpayOrderId || 'Unavailable'}</dd></div><div className="payment-amount-row"><dt>Amount paid</dt><dd>{currency(payment.amountPaid, payment.currency || currencyCode)} <span>{payment.currency || currencyCode}</span></dd></div></dl> : <p className="order-muted">Verified payment details are unavailable.</p>}
  </section>
}

function DeliveryEstimate({ start, end }) {
  return <section className="delivery-estimate"><span className="estimate-icon"><Truck size={19} /></span><div><span className="eyebrow">ESTIMATED DELIVERY</span><strong>{dateRange(start, end)}</strong><p>Standard delivery · Estimate only, no live courier tracking</p></div><Clock3 size={16} className="estimate-clock" /></section>
}

function OrderSummary({ order }) {
  return <aside className="order-panel order-summary-panel"><span className="eyebrow">THE LITTLE DETAILS</span><h2>Order summary</h2><dl className="order-data-list order-price-list"><div><dt>Items subtotal</dt><dd>{currency(order.subtotal, order.currency)}</dd></div><div><dt>Delivery</dt><dd>{Number(order.deliveryAmount) ? currency(order.deliveryAmount, order.currency) : 'Complimentary'}</dd></div>{Number(order.discountAmount) > 0 ? <div><dt>Discount</dt><dd>−{currency(order.discountAmount, order.currency)}</dd></div> : null}{Number(order.taxAmount) > 0 ? <div><dt>Tax</dt><dd>{currency(order.taxAmount, order.currency)}</dd></div> : null}<div className="order-total-line"><dt>Total paid</dt><dd>{currency(order.totalAmount, order.currency)} <span>{order.currency}</span></dd></div></dl><p className="order-summary-note">Your total reflects the prices confirmed at checkout.</p></aside>
}

export function OrdersPage() {
  const [orders, setOrders] = useState(null)
  const [error, setError] = useState('')
  const navigate = useNavigate()
  useEffect(() => {
    let active = true
    getOrders().then(result => { if (active) setOrders(result) }).catch(err => {
      if (!active) return
      if (err.status === 401) navigate('/login', { replace: true })
      else setError('We could not load your orders right now. Please try again.')
    })
    return () => { active = false }
  }, [navigate])

  return <OrderPageFrame><header className="orders-heading"><span className="eyebrow">A RECORD OF THE THINGS YOU LOVE</span><h1>My <em>orders.</em></h1><p>Your Shringara purchases, thoughtfully gathered in one place.</p></header>
    {error ? <div className="orders-empty" role="alert"><p>{error}</p><button className="button button-outline" onClick={() => window.location.reload()}>TRY AGAIN</button></div>
      : orders === null ? <div className="orders-empty" role="status">Gathering your orders…</div>
        : orders.length === 0 ? <div className="orders-empty"><span className="orders-empty-icon"><PackageCheck size={25} /></span><h2>No orders yet.</h2><p>Your next favourite is waiting to be found.</p><Link to="/shop" className="button button-dark">EXPLORE THE COLLECTION <ArrowRight size={16} /></Link></div>
          : <section className="orders-list" aria-label="Your orders">{orders.map(order => {
            const preview = order.preview
            return <article className="order-card" key={order.orderId}><div className="order-card-main"><div className="order-card-top"><div><span className="eyebrow">ORDER #{order.orderId}</span><p>Placed {dateTime(order.orderDate)}</p></div><span className="order-status">{statusLabel(order.status)}</span></div><div className="order-card-product">{preview ? <><img src={preview.imageUrl || '/product-placeholder.svg'} alt="" loading="lazy" onError={event => { event.currentTarget.src = '/product-placeholder.svg' }} /><div><strong>{preview.productName}</strong><span>{order.itemCount} {order.itemCount === 1 ? 'piece' : 'pieces'} in this order</span></div></> : <span>{order.itemCount} items</span>}</div><div className="order-card-bottom"><div className="order-card-amount"><span>Total paid</span><strong>{currency(order.totalAmount, order.currency)}</strong></div><div className="order-card-payment"><span>Payment</span><strong className="payment-success-status">{order.paymentStatus || 'Verified'}</strong></div><Link to={`/orders/${order.orderId}`} className="button button-outline">VIEW ORDER <ArrowRight size={15} /></Link></div></div></article>
          })}</section>}
  </OrderPageFrame>
}

export function OrderDetailsPage() {
  const { id } = useParams()
  const [order, setOrder] = useState(null)
  const [error, setError] = useState('')
  const [loadAttempt, setLoadAttempt] = useState(0)
  const [returnRows,setReturnRows]=useState([]),[returnItem,setReturnItem]=useState(''),[returnQty,setReturnQty]=useState(1),[returnReason,setReturnReason]=useState(''),[returnBusy,setReturnBusy]=useState(false),[returnMessage,setReturnMessage]=useState('')
  const navigate = useNavigate()
  useEffect(() => {
    let active = true
    setOrder(null)
    setError('')
    getOrder(id).then(result => {
      if (!active) return
      if (!result || !Array.isArray(result.items)) {
        setError('The order details response was incomplete. Please try again.')
        return
      }
      setOrder(result)
      setReturnItem(String(result.items[0]?.orderItemId || ''))
    }, err => {
      if (!active) return
      if (err.status === 401) navigate('/login', { replace: true })
      else setError(err.status === 404 ? 'We could not find that order in your account.' : 'We could not load these order details right now.')
    })
    request('/returns').then(result=>{if(active)setReturnRows(result.filter(x=>String(x.orderId)===String(id)))}).catch(()=>{})
    return () => { active = false }
  }, [id, navigate, loadAttempt])

  const submitReturn=async event=>{event.preventDefault();setReturnBusy(true);setReturnMessage('');try{const result=await request('/returns',{method:'POST',body:{orderId:Number(id),orderItemId:Number(returnItem),quantity:Number(returnQty),reason:returnReason}});setReturnRows(old=>[result,...old]);setReturnReason('');setReturnMessage('Return request submitted.')}catch(e){setReturnMessage(e.message)}finally{setReturnBusy(false)}}

  return <OrderPageFrame detail><Link to="/orders" className="order-back-link"><ArrowLeft size={15} /> ALL ORDERS</Link>
    {error ? <div className="orders-empty" role="alert"><p>{error}</p><button className="button button-outline" onClick={() => setLoadAttempt(attempt => attempt + 1)}>TRY AGAIN</button></div> : !order ? <div className="orders-empty" role="status">Loading order details…</div> : <>
      <header className="order-detail-heading"><div className="order-title-block"><span className="eyebrow">A LITTLE SOMETHING FOR YOUR HOME</span><h1>Order <em>#{order.orderId}</em></h1><p>Placed on {dateTime(order.orderDate)}</p></div><span className="order-status order-status-large">{statusLabel(order.status)}</span></header>
      <DeliveryEstimate start={order.estimatedDeliveryStart} end={order.estimatedDeliveryEnd} />
      {order.trackingNumber&&<p className="order-tracking-note">{order.courierName||'Courier'} tracking: <strong>{order.trackingNumber}</strong>{order.estimatedDeliveryAt?` · Estimated ${dateTime(order.estimatedDeliveryAt)}`:''}</p>}
      <StatusTimeline status={order.status} />
      <div className="order-detail-layout"><section className="order-panel order-items-panel"><div className="order-panel-heading"><div><span className="eyebrow">A HOME TAKING SHAPE</span><h2>{order.itemCount} {order.itemCount === 1 ? 'considered piece' : 'considered pieces'}</h2></div></div>{order.items.map(item => <OrderItemRow item={item} currencyCode={order.currency} key={`${item.productId}-${item.sku}`} />)}</section><OrderSummary order={order} /></div>
      <div className="order-support-grid"><DeliveryAddress address={order.deliveryAddress} /><PaymentPanel payment={order.payment} currencyCode={order.currency} /></div>
      {order.status==='DELIVERED'&&<section className="order-panel return-request-panel"><h2>Request a return</h2><form onSubmit={submitReturn}><label>Product<select value={returnItem} required onChange={e=>{setReturnItem(e.target.value);setReturnQty(1)}}>{order.items.map(item=><option key={item.orderItemId} value={item.orderItemId}>{item.productName}</option>)}</select></label><label>Quantity<input type="number" min="1" max={order.items.find(x=>String(x.orderItemId)===returnItem)?.quantity||1} value={returnQty} onChange={e=>setReturnQty(e.target.value)}/></label><label>Reason<textarea required maxLength="500" value={returnReason} onChange={e=>setReturnReason(e.target.value)}/></label><button className="button button-dark" disabled={returnBusy}>{returnBusy?'SUBMITTING…':'SUBMIT RETURN REQUEST'}</button></form>{returnMessage&&<p role="status">{returnMessage}</p>}{returnRows.map(row=><p key={row.id}>Request #{row.id}: {row.status.replaceAll('_',' ')}{row.rejectionReason?` — ${row.rejectionReason}`:''}</p>)}</section>}
      <footer className="order-detail-actions"><p>Thank you for bringing Shringara into your home.</p><div><Link to="/shop" className="button button-dark">CONTINUE SHOPPING <ArrowRight size={16} /></Link><Link to="/orders" className="button button-outline">VIEW ALL ORDERS</Link></div></footer>
    </>}
  </OrderPageFrame>
}
