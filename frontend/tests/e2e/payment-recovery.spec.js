import { test, expect } from '@playwright/test'

const paymentOrder = {
  keyId: 'rzp_test_playwright', razorpayOrderId: 'order_test123', amount: 355000,
  currency: 'INR', subtotal: 355000, delivery: 0, discount: 0,
}
const delivery = {
  recipientName: 'Playwright Customer', phone: '9876543210', addressLine1: '1 Test Road',
  addressLine2: '', city: 'Mumbai', region: 'Maharashtra', postalCode: '400001', countryCode: 'IN',
}
const order = {
  orderId: 88001, orderDate: '2026-12-20T10:00:00Z', status: 'PROCESSING', paymentStatus: 'SUCCESS',
  subtotal: 3550, deliveryAmount: 0, discountAmount: 0, taxAmount: 0, totalAmount: 3550, currency: 'INR',
  itemCount: 1, items: [], deliveryAddress: delivery,
  payment: { method: 'Razorpay', status: 'SUCCESS', paymentId: 'pay_test123', razorpayOrderId: 'order_test123', amountPaid: 3550, currency: 'INR', paidAt: '2026-12-20T10:00:00Z' },
}

async function openPendingCheckout(page) {
  await page.addInitScript(({ order, delivery }) => {
    localStorage.setItem('shringara-access-token', 'playwright-payment-test-token')
    if (!localStorage.getItem('payment-recovery-test-seeded')) {
      localStorage.setItem('shringara-cart', JSON.stringify([{
        id: 7, name: 'Test Table Lamp', category: 'Lighting', price: 3550, stock: 3, quantity: 1, images: [],
      }]))
      sessionStorage.setItem('shringara-pending-payment-verification', JSON.stringify({
        orderId: order.razorpayOrderId, order, delivery,
      }))
      localStorage.setItem('payment-recovery-test-seeded', 'yes')
    }
  }, { order: paymentOrder, delivery })
  await page.route('**/api/**', async route => {
    const url = new URL(route.request().url())
    if (url.pathname.endsWith('/auth/me')) return route.fulfill({ json: { id: 7, name: 'Playwright Customer', email: 'customer@example.test', role: 'CUSTOMER', status: 'ACTIVE' } })
    if (url.pathname.endsWith('/store-settings')) return route.fulfill({ json: { storeName: 'Shringara Interiors', shippingCharge: 350, freeShippingThreshold: 5000, storeOpen: true } })
    if (url.pathname.endsWith('/categories') || url.pathname.endsWith('/products') || url.pathname.endsWith('/collections') || url.pathname.endsWith('/banners')) return route.fulfill({ json: [] })
    if (url.pathname.endsWith('/notifications/unread-count')) return route.fulfill({ json: { count: 0 } })
    if (url.pathname.endsWith('/orders/88001')) return route.fulfill({ json: order })
    if (url.pathname.endsWith('/orders')) return route.fulfill({ json: [{
      orderId: order.orderId, orderDate: order.orderDate, status: order.status, paymentStatus: 'SUCCESS',
      totalAmount: order.totalAmount, currency: order.currency, itemCount: order.itemCount,
      preview: { productName: 'Test Table Lamp', imageUrl: '/product-placeholder.svg' },
    }] })
    if (url.pathname.endsWith('/returns')) return route.fulfill({ json: [] })
    return route.fulfill({ json: {} })
  })
  await page.goto('/checkout')
}

test('pending verification survives refresh and recovery request contains no signature', async ({ page }) => {
  let requestBody
  await openPendingCheckout(page)
  await page.reload()
  await page.route('**/api/payments/recover', async route => {
    requestBody = route.request().postDataJSON()
    await route.fulfill({ json: { status: 'PENDING', message: 'Still checking; do not pay again.' } })
  })

  await expect(page.getByRole('button', { name: /RETRY PAYMENT VERIFICATION/i })).toBeVisible()
  await page.getByRole('button', { name: /RETRY PAYMENT VERIFICATION/i }).click()
  await expect(page.getByText('Still checking; do not pay again.')).toBeVisible()
  expect(requestBody).toEqual({ razorpayOrderId: paymentOrder.razorpayOrderId, delivery })
  expect(JSON.stringify(requestBody)).not.toContain('razorpaySignature')
  await expect.poll(() => page.evaluate(() => JSON.parse(sessionStorage.getItem('shringara-pending-payment-verification') || 'null')?.orderId)).toBe(paymentOrder.razorpayOrderId)
})

test('confirmed cancellation clears pending state and leaves the cart intact', async ({ page }) => {
  await openPendingCheckout(page)
  await page.route('**/api/payments/recover', route => route.fulfill({ json: { status: 'CANCELLED', message: 'Razorpay confirmed cancellation.' } }))

  await page.getByRole('button', { name: /RETRY PAYMENT VERIFICATION/i }).click()

  await expect(page.getByText('Razorpay confirmed cancellation.')).toBeVisible()
  await expect(page.getByRole('button', { name: 'PAY NOW' })).toBeVisible()
  expect(await page.evaluate(() => sessionStorage.getItem('shringara-pending-payment-verification'))).toBeNull()
  expect(await page.evaluate(() => JSON.parse(localStorage.getItem('shringara-cart') || '[]').length)).toBe(1)
})

test('successful recovery navigates to persisted order details', async ({ page }) => {
  await openPendingCheckout(page)
  await page.route('**/api/orders/88001', route => route.fulfill({ json: order }))
  await page.route('**/api/returns', route => route.fulfill({ json: [] }))
  await page.route('**/api/payments/recover', route => route.fulfill({ json: {
    status: 'SUCCESS', razorpayPaymentId: 'pay_test123', message: 'Order placed.', order,
  } }))

  await page.getByRole('button', { name: /RETRY PAYMENT VERIFICATION/i }).click()

  await page.waitForURL('**/orders/88001')
  await expect(page.getByRole('heading', { name: /Order #88001/ })).toBeVisible()
  await expect(page.getByText('pay_test123')).toBeVisible()
  await page.reload()
  await expect(page.getByRole('heading', { name: /Order #88001/ })).toBeVisible()
  await page.goto('/orders')
  await expect(page.getByText('ORDER #88001')).toBeVisible()
  await expect.poll(() => page.evaluate(() => JSON.parse(localStorage.getItem('shringara-cart') || '[]').length)).toBe(0)
  expect(await page.evaluate(() => sessionStorage.getItem('shringara-pending-payment-verification'))).toBeNull()
})

test('an authenticated customer can rediscover a payment attempt without session storage', async ({ page }) => {
  await page.addInitScript(() => {
    localStorage.setItem('shringara-access-token', 'playwright-payment-test-token')
    localStorage.setItem('shringara-cart', JSON.stringify([{ id: 7, name: 'Test Table Lamp', category: 'Lighting', price: 3550, stock: 3, quantity: 1, images: [] }]))
  })
  let recoveryRequest
  let releaseRecoverableResponse
  const recoverableResponseGate = new Promise(resolve => { releaseRecoverableResponse = resolve })
  await page.route('**/api/**', async route => {
    const url = new URL(route.request().url())
    if (url.pathname.endsWith('/auth/me')) return route.fulfill({ json: { id: 7, name: 'Playwright Customer', email: 'customer@example.test', role: 'CUSTOMER', status: 'ACTIVE' } })
    if (url.pathname.endsWith('/payments/recoverable')) {
      await recoverableResponseGate
      return route.fulfill({ json: [{ paymentAttemptId: 91, razorpayOrderId: null, status: 'PENDING', amount: 3550, currency: 'INR' }] })
    }
    if (url.pathname.endsWith('/payments/recover')) {
      recoveryRequest = route.request().postDataJSON()
      return route.fulfill({ json: { status: 'PENDING', message: 'Razorpay has not confirmed the existing order. Do not pay again.' } })
    }
    if (url.pathname.endsWith('/store-settings')) return route.fulfill({ json: { storeName: 'Shringara Interiors', shippingCharge: 350, freeShippingThreshold: 5000, storeOpen: true } })
    if (url.pathname.endsWith('/categories') || url.pathname.endsWith('/products') || url.pathname.endsWith('/collections') || url.pathname.endsWith('/banners')) return route.fulfill({ json: [] })
    if (url.pathname.endsWith('/notifications/unread-count')) return route.fulfill({ json: { count: 0 } })
    return route.fulfill({ json: {} })
  })
  await page.goto('/checkout')
  await expect(page.getByRole('button', { name: 'PAY NOW' })).toBeDisabled()
  releaseRecoverableResponse()
  await expect(page.getByText(/found an unresolved payment attempt/i)).toBeVisible()
  await page.getByLabel('Full name').fill('Playwright Customer')
  await page.getByLabel('Phone number').fill('9876543210')
  await page.getByLabel('Address line 1').fill('1 Test Road')
  await page.getByLabel('City').fill('Mumbai')
  await page.getByLabel('Postal code').fill('400001')
  await page.getByRole('button', { name: /RETRY PAYMENT VERIFICATION/i }).click()
  await expect(page.getByText(/Razorpay has not confirmed the existing order/i)).toBeVisible()
  expect(recoveryRequest.paymentAttemptId).toBe(91)
  expect(recoveryRequest.razorpayOrderId).toBeUndefined()
})

for (const refund of [
  { status: 'REFUNDED', message: 'Razorpay confirms this payment was refunded. Contact support for review.' },
  { status: 'PARTIALLY_REFUNDED', message: 'Razorpay reports a partial refund. Contact support for review.' },
]) {
  test(`${refund.status.toLowerCase()} payment stays in manual review and cannot be retried`, async ({ page }) => {
    await openPendingCheckout(page)
    await page.route('**/api/payments/recover', route => route.fulfill({ json: refund }))

    await page.getByRole('button', { name: /RETRY PAYMENT VERIFICATION/i }).click()

    await expect(page.getByText(refund.message)).toBeVisible()
    await expect(page.getByText(/contact support for manual review/i)).toBeVisible()
    await expect(page.getByRole('button', { name: /PAY NOW|RETRY PAYMENT VERIFICATION|RETRY ORDER RECOVERY/i })).toHaveCount(0)
    await expect.poll(() => page.evaluate(() => JSON.parse(sessionStorage.getItem('shringara-pending-payment-verification') || 'null')?.status)).toBe(refund.status)
  })
}

for (const priorStatus of ['FAILED', 'CANCELLED']) {
  test(`sessionless ${priorStatus.toLowerCase()} attempt can recover a late capture without another payment`, async ({ page }) => {
    await page.addInitScript(() => {
      localStorage.setItem('shringara-access-token', 'playwright-payment-test-token')
      localStorage.setItem('shringara-cart', JSON.stringify([{
        id: 7, name: 'Test Table Lamp', category: 'Lighting', price: 3550, stock: 3, quantity: 1, images: [],
      }]))
    })
    let recoveryRequest
    let createOrderRequests = 0
    await page.route('**/api/**', async route => {
      const url = new URL(route.request().url())
      if (url.pathname.endsWith('/auth/me')) return route.fulfill({ json: { id: 7, name: 'Playwright Customer', email: 'customer@example.test', role: 'CUSTOMER', status: 'ACTIVE' } })
      if (url.pathname.endsWith('/payments/recoverable')) return route.fulfill({ json: [{
        paymentAttemptId: 91, razorpayOrderId: paymentOrder.razorpayOrderId, status: priorStatus, amount: 3550, currency: 'INR',
      }] })
      if (url.pathname.endsWith('/payments/recover')) {
        recoveryRequest = route.request().postDataJSON()
        return route.fulfill({ json: { status: 'SUCCESS', razorpayPaymentId: 'pay_test123', message: 'Order placed.', order } })
      }
      if (url.pathname.endsWith('/payments/create-order')) createOrderRequests += 1
      if (url.pathname.endsWith('/store-settings')) return route.fulfill({ json: { storeName: 'Shringara Interiors', shippingCharge: 350, freeShippingThreshold: 5000, storeOpen: true } })
      if (url.pathname.endsWith('/categories') || url.pathname.endsWith('/products') || url.pathname.endsWith('/collections') || url.pathname.endsWith('/banners')) return route.fulfill({ json: [] })
      if (url.pathname.endsWith('/notifications/unread-count')) return route.fulfill({ json: { count: 0 } })
      if (url.pathname.endsWith('/orders/88001')) return route.fulfill({ json: order })
      return route.fulfill({ json: {} })
    })
    await page.goto('/checkout')
    await expect(page.getByText(/found an unresolved payment attempt/i)).toBeVisible()
    await page.getByLabel('Full name').fill('Playwright Customer')
    await page.getByLabel('Phone number').fill('9876543210')
    await page.getByLabel('Address line 1').fill('1 Test Road')
    await page.getByLabel('City').fill('Mumbai')
    await page.getByLabel(/State \/ region/).fill('Maharashtra')
    await page.getByLabel('Postal code').fill('400001')
    await page.getByRole('button', { name: /RETRY PAYMENT VERIFICATION/i }).click()

    await page.waitForURL('**/orders/88001')
    expect(recoveryRequest).toEqual({ razorpayOrderId: paymentOrder.razorpayOrderId, delivery })
    expect(createOrderRequests).toBe(0)
  })
}
