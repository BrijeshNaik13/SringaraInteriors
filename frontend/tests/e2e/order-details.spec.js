import { test, expect } from '@playwright/test'

const populatedOrder = {
  orderId: 30003,
  orderDate: '2026-12-20T10:00:00Z',
  status: 'PLACED',
  paymentStatus: 'SUCCESS',
  subtotal: 6900,
  deliveryAmount: 0,
  discountAmount: 0,
  taxAmount: 0,
  totalAmount: 6900,
  currency: 'INR',
  itemCount: 1,
  items: [{
    orderItemId: 81003,
    productId: 42,
    productName: 'Handcrafted Table Lamp',
    category: 'Lighting',
    sku: 'LAMP-042',
    imageUrl: '/product-placeholder.svg',
    quantity: 1,
    unitPrice: 6900,
    itemTotal: 6900,
  }],
  deliveryAddress: {
    recipientName: 'Test Customer',
    phone: '9876543210',
    addressLine1: '1 Test Road',
    addressLine2: '',
    city: 'Mumbai',
    region: 'Maharashtra',
    postalCode: '400001',
    countryCode: 'IN',
  },
  estimatedDeliveryStart: '2026-12-25T10:00:00Z',
  estimatedDeliveryEnd: '2026-12-28T10:00:00Z',
  payment: {
    method: 'Razorpay',
    status: 'SUCCESS',
    paymentId: 'pay_test_order_details',
    razorpayOrderId: 'order_test_order_details',
    amountPaid: 6900,
    currency: 'INR',
    paidAt: '2026-12-20T10:00:00Z',
  },
  deliveryStatus: 'PROCESSING',
  trackingNumber: null,
  courierName: null,
  estimatedDeliveryAt: null,
}

async function setupOrderPage(page, orderHandler) {
  await page.addInitScript(() => localStorage.setItem('shringara-access-token', 'playwright-order-test-token'))
  await page.route('**/api/**', async route => {
    const url = new URL(route.request().url())
    if (url.pathname.endsWith('/orders/30003')) return orderHandler(route)
    if (url.pathname.endsWith('/returns')) return route.fulfill({ json: [] })
    if (url.pathname.endsWith('/auth/me')) return route.fulfill({ json: { id: 7, role: 'CUSTOMER' } })
    if (url.pathname.endsWith('/store-settings')) return route.fulfill({ json: {} })
    if (url.pathname.endsWith('/categories') || url.pathname.endsWith('/products') || url.pathname.endsWith('/collections') || url.pathname.endsWith('/banners')) return route.fulfill({ json: [] })
    if (url.pathname.endsWith('/notifications/unread-count')) return route.fulfill({ json: { count: 0 } })
    return route.fulfill({ json: {} })
  })
}

test('renders a populated order-details response from the API', async ({ page }) => {
  await setupOrderPage(page, route => route.fulfill({ json: populatedOrder }))

  await page.goto('/orders/30003')

  await expect(page.getByRole('heading', { name: 'Order #30003' })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Handcrafted Table Lamp' })).toBeVisible()
  await expect(page.getByText('Test Customer')).toBeVisible()
  await expect(page.getByText('pay_test_order_details')).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Order summary' })).toBeVisible()
  await expect(page.getByText('₹6,900').first()).toBeVisible()
  await expect(page.getByRole('alert')).toHaveCount(0)
})

test('a successful retry replaces a prior order-details request error', async ({ page }) => {
  let requests = 0
  let allowSuccess = false
  await setupOrderPage(page, route => {
    requests += 1
    return allowSuccess
      ? route.fulfill({ json: populatedOrder })
      : route.fulfill({ status: 503, json: { code: 'DATABASE_UNAVAILABLE', message: 'The database is temporarily unavailable. Please try again.' } })
  })

  await page.goto('/orders/30003')
  await expect(page.getByText('We could not load these order details right now.')).toBeVisible()
  const requestsBeforeRetry = requests
  allowSuccess = true
  await page.getByRole('button', { name: 'TRY AGAIN' }).click()

  await expect(page.getByRole('heading', { name: 'Order #30003' })).toBeVisible()
  await expect(page.getByText('We could not load these order details right now.')).toHaveCount(0)
  expect(requests).toBeGreaterThan(requestsBeforeRetry)
})
