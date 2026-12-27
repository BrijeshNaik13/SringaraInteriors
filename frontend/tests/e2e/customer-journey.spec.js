import { test, expect } from '@playwright/test'

const productId = '15' // Fixture product used by the mocked customer journeys.
const mockProfile = { name: 'Playwright Customer', email: 'customer@example.test', role: 'CUSTOMER', status: 'ACTIVE' }
const mockOrder = {
  orderId: 990001, orderDate: '2026-12-01T10:00:00Z', status: 'PROCESSING', paymentStatus: 'SUCCESS',
  totalAmount: 3550, currency: 'INR', itemCount: 1,
  preview: { productName: 'Test Cushion', imageUrl: '/product-placeholder.svg' },
}

const diyaBowl = {
  id: 15, sku: 'BOWL-015', name: 'Diya Decorative Bowl', categoryId: 2,
  category: 'Decorative Accessories', description: 'A handcrafted decorative bowl.',
  price: 3200, rating: 4.6, stock: 10,
  images: ['https://images.unsplash.com/photo-1578500494198-246f612d3b3d'],
  material: 'Ceramic', dimensions: '20 cm', careInstructions: 'Wipe clean.',
  isNew: false, isFeatured: true, status: 'ACTIVE',
}
const secondDecorativeProduct = {
  ...diyaBowl, id: 16, sku: 'BOWL-016', name: 'Hand-painted Serving Bowl', price: 7000, stock: 0,
}
const thirdDecorativeProduct = {
  ...diyaBowl, id: 18, sku: 'LANTERN-018', name: 'Decorative Lantern', price: 5000, stock: 4,
}
const ariaChair = {
  ...diyaBowl, id: 17, sku: 'CHAIR-017', name: 'Aria Lounge Chair',
  categoryId: 1, category: 'Furniture', price: 14500,
}
const mockSettings = {
  id: 1, storeName: 'Shringara Interiors', description: 'Objects with intention. Spaces with soul.',
  logoUrl: null, contactEmail: 'hello@example.test', contactPhone: '9876543210', address: 'Test address',
  currency: 'INR', taxPercent: 0, shippingCharge: 350, freeShippingThreshold: 5000,
  deliveryMinDays: 5, deliveryMaxDays: 8, instagramUrl: null, facebookUrl: null, pinterestUrl: null,
  open: true, updatedAt: '2026-12-27T10:00:00Z',
}
const deliveredOrder = {
  orderId: 990002, orderDate: '2026-12-01T10:00:00Z', status: 'DELIVERED', paymentStatus: 'SUCCESS',
  subtotal: 3200, deliveryAmount: 350, discountAmount: 0, taxAmount: 0, totalAmount: 3550, currency: 'INR',
  itemCount: 1,
  items: [{ orderItemId: 990021, productId: 15, productName: 'Diya Decorative Bowl', category: 'Decorative Accessories',
    sku: 'BOWL-015', imageUrl: diyaBowl.images[0], quantity: 1, unitPrice: 3200, itemTotal: 3200 }],
  deliveryAddress: { recipientName: 'Playwright Customer', phone: '9876543210', addressLine1: '1 Test Road',
    addressLine2: '', city: 'Mumbai', region: 'Maharashtra', postalCode: '400001', countryCode: 'IN' },
  estimatedDeliveryStart: '2026-12-02T10:00:00Z', estimatedDeliveryEnd: '2026-12-04T10:00:00Z',
  payment: { method: 'Razorpay', status: 'SUCCESS', paymentId: 'pay_journey_fixture',
    razorpayOrderId: 'order_journey_fixture', amountPaid: 3550, currency: 'INR', paidAt: '2026-12-01T10:00:00Z' },
  deliveryStatus: 'DELIVERED', trackingNumber: null, courierName: null, estimatedDeliveryAt: null,
}
const checkoutOrder = {
  ...deliveredOrder, orderId: 990003, status: 'PLACED', deliveryStatus: 'PROCESSING',
  payment: { ...deliveredOrder.payment, razorpayOrderId: 'order_journey_checkout', paymentId: 'pay_journey_checkout' },
}
const unexpectedApiRequests = new WeakMap()

async function mockCustomerJourneyApis(page) {
  const unexpected = []
  unexpectedApiRequests.set(page, unexpected)
  await page.route('**/api/**', async route => {
    const url = new URL(route.request().url())
    const path = url.pathname
    if (path.endsWith('/auth/me')) return route.fulfill({ json: mockProfile })
    if (path.endsWith('/auth/login')) return route.fulfill({ status: 401, json: { message: 'Invalid credentials.' } })
    if (path.endsWith('/auth/register')) return route.fulfill({ status: 201, json: {
      message: 'Verification code sent to your email.',
      account: { id: 990001, username: 'playwright.customer', email: 'customer@example.test', role: 'CUSTOMER' },
    } })
    if (path.endsWith('/store-settings')) return route.fulfill({ json: mockSettings })
    if (path.endsWith('/categories')) return route.fulfill({ json: [
      { id: 1, name: 'Furniture', description: null, imageUrl: '/product-placeholder.svg', productCount: 1, parentCategoryId: null, subcategories: [] },
      { id: 2, name: 'Decorative Accessories', description: null, imageUrl: '/product-placeholder.svg', productCount: 3, parentCategoryId: null, subcategories: [] },
    ] })
    if (path.endsWith('/collections') || path.endsWith('/banners')) return route.fulfill({ json: [] })
    if (path.endsWith('/notifications/unread-count')) return route.fulfill({ json: { count: 0 } })
    if (path.endsWith('/admin/dashboard')) return route.fulfill({ json: { totalOrders: 0, totalProducts: 0 } })
    if (path.endsWith('/payments/recoverable')) return route.fulfill({ json: [] })
    if (path.endsWith('/products/15/reviews')) return route.fulfill({ json: { productId: 15, reviews: [], averageRating: 0, count: 0 } })
    if (path.endsWith('/products/15')) return route.fulfill({ json: diyaBowl })
    if (path.endsWith('/products')) {
      const query = (url.searchParams.get('q') || '').toLowerCase()
      let products = [diyaBowl, secondDecorativeProduct, thirdDecorativeProduct, ariaChair]
      if (query) products = products.filter(product => product.name.toLowerCase().includes(query))
      else if (url.searchParams.has('categoryId') || url.searchParams.has('category')) products = products.filter(product => product.categoryId === 2)
      const maxPrice = Number(url.searchParams.get('maxPrice') || 60000)
      products = products.filter(product => product.price <= maxPrice)
      if (url.searchParams.get('inStock') === 'true') products = products.filter(product => product.stock > 0)
      const sort = url.searchParams.get('sort')
      if (sort === 'price-low') products.sort((a, b) => a.price - b.price)
      if (sort === 'price-high') products.sort((a, b) => b.price - a.price)
      return route.fulfill({ json: products })
    }
    if (path.endsWith('/coupons/validate')) return route.fulfill({ json: { code: 'SAFE10', subtotal: 320000, delivery: 35000, discount: 32000, amount: 323000 } })
    if (path.endsWith('/orders')) return route.fulfill({ json: [mockOrder] })
    if (/\/orders\/\d+$/.test(path)) return route.fulfill({ json: deliveredOrder })
    if (path.endsWith('/returns') && route.request().method() === 'GET') return route.fulfill({ json: [] })
    unexpected.push(`${route.request().method()} ${path}`)
    return route.fulfill({ status: 501, json: { message: `No Playwright API fixture for ${route.request().method()} ${path}` } })
  })
}

test.beforeEach(async ({ page }) => {
  await mockCustomerJourneyApis(page)
})

test.afterEach(async ({ page }) => {
  expect(unexpectedApiRequests.get(page) || []).toEqual([])
})

async function setCustomerSession(page) {
  await page.addInitScript(() => localStorage.setItem('shringara-access-token', 'playwright-safe-test-token'))
  await page.route('**/api/auth/me', route => route.fulfill({ json: mockProfile }))
  await page.route('**/api/notifications/unread-count', route => route.fulfill({ json: { count: 0 } }))
  await page.goto('/')
  await page.evaluate(() => localStorage.setItem('shringara-access-token', 'playwright-safe-test-token'))
}

test('home loads products and categories from mocked API fixtures', async ({ page }) => {
  const apiResponses = []
  page.on('response', response => { if (response.url().includes('/api/')) apiResponses.push([response.url(), response.status()]) })
  const settingsPromise = page.waitForResponse(response => response.url().endsWith('/api/store-settings'))
  await page.goto('/')
  const settingsResponse = await settingsPromise
  expect(settingsResponse.status()).toBe(200)
  const settings = await settingsResponse.json()
  await expect(page.locator('.brand-name')).toHaveText(settings.storeName)
  await expect(page.locator('.announcement')).toContainText(Number(settings.freeShippingThreshold).toLocaleString('en-IN'))
  await expect(page.locator('.hero h1')).toBeVisible()
  await expect(page.locator('.category-grid .category-tile').first()).toBeVisible()
  await expect(page.locator('.home-product-grid .product-card').first()).toBeVisible()
  expect(apiResponses.some(([url, status]) => url.includes('/api/products') && status === 200)).toBeTruthy()
  expect(apiResponses.some(([url, status]) => url.includes('/api/categories') && status === 200)).toBeTruthy()
  expect(apiResponses.some(([url, status]) => url.includes('/api/collections') && status === 200)).toBeTruthy()
  expect(apiResponses.some(([url, status]) => url.includes('/api/banners') && status === 200)).toBeTruthy()
})

test('shop search and category, price, availability and sort filters use catalogue results', async ({ page }) => {
  await page.goto('/shop?q=Aria')
  await expect(page.getByText('Aria Lounge Chair')).toBeVisible()
  await page.goto('/shop?category=Decorative%20Accessories')
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(3)
  await page.getByLabel('In stock').check()
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(2)
  await page.getByLabel('In stock').uncheck()
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(3)
  await page.getByLabel('Maximum price').fill('6000')
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(2)
  await page.getByLabel('Sort by').selectOption('high')
  await expect(page.locator('.shop-grid .product-card').first()).toContainText('Decorative Lantern')
  await page.getByLabel('Sort by').selectOption('low')
  await expect(page.locator('.shop-grid .product-card').first()).toContainText('Diya Decorative Bowl')
  await page.getByLabel('Maximum price').fill('15000')
  await page.getByLabel('In stock').check()
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(2)
})

test('product details load mocked product data and add to wishlist', async ({ page }) => {
  await page.goto(`/product/${productId}`)
  await expect(page.locator('.product-detail-copy h1')).toHaveText('Diya Decorative Bowl')
  await expect(page.locator('.gallery-main img')).toHaveAttribute('src', /images\.unsplash\.com/)
  await page.getByRole('button', { name: /SAVE TO WISHLIST/i }).click()
  await expect(page.getByRole('button', { name: /SAVED TO YOUR WISHLIST/i })).toBeVisible()
  await page.reload()
  await page.goto('/wishlist')
  await expect(page.getByText('Diya Decorative Bowl')).toBeVisible()
})

test('wishlist item moves to cart and is removed from wishlist', async ({ page }) => {
  await page.goto(`/product/${productId}`)
  await page.getByRole('button', { name: /SAVE TO WISHLIST/i }).click()
  await page.goto('/wishlist')
  await page.getByRole('button', { name: /MOVE TO BAG/i }).click()
  await expect(page.getByText('Your wishlist is waiting for something beautiful.')).toBeVisible()
  await page.goto('/cart')
  await expect(page.getByText('Diya Decorative Bowl')).toBeVisible()
})

test('cart quantity controls keep subtotal and shipping totals valid', async ({ page }) => {
  await page.goto('/')
  await page.evaluate(value => localStorage.setItem('shringara-cart', JSON.stringify([{ ...value, quantity: 1 }])), diyaBowl)
  await page.goto('/cart')
  await expect(page.locator('.cart-page-line')).toBeVisible()
  await page.getByRole('button', { name: 'Increase' }).first().click()
  await expect(page.locator('.cart-page-line .quantity-control span').first()).toHaveText('2')
  await page.getByRole('button', { name: 'Decrease' }).first().click()
  await expect(page.locator('.cart-page-line .quantity-control span').first()).toHaveText('1')
  await expect(page.locator('.summary-total')).toContainText('3,550')
  await page.getByRole('button', { name: 'Decrease' }).first().click()
  await expect(page.locator('.cart-page-line')).toHaveCount(0)
})

test('registration form validates and routes successful registration to email verification', async ({ page }) => {
  await page.route('**/api/auth/register', route => route.fulfill({ status: 201, json: { message: 'Verification email sent.' } }))
  await page.goto('/register')
  await page.getByLabel('Full name').fill('Playwright Customer')
  await page.getByLabel('Email address', { exact: true }).fill('customer@example.test')
  await page.getByLabel('Password', { exact: true }).fill('safe-test-password-123')
  await page.getByLabel('Confirm password').fill('safe-test-password-123')
  await page.getByRole('button', { name: /CREATE MY ACCOUNT/i }).click()
  await expect(page).toHaveURL(/verify-email/)
})

test('login displays invalid credentials without creating an account', async ({ page }) => {
  await page.route('**/api/auth/login', route => route.fulfill({ status: 401, json: { message: 'Invalid credentials.' } }))
  await page.goto('/login')
  await page.getByLabel('Email address', { exact: true }).fill('customer@example.test')
  await page.getByLabel('Password').fill('wrong-test-password')
  await page.getByRole('button', { name: /SIGN IN/i }).click()
  await expect(page.getByText('Invalid email or password.', { exact: true })).toBeVisible()
})

test('successful customer login persists the session across a refresh', async ({ page }) => {
  await page.route('**/api/auth/login', route => route.fulfill({ json: {
    accessToken: 'playwright-safe-test-token', tokenType: 'Bearer', expiresIn: 3600,
    account: { id: 990001, username: 'playwright.customer', email: 'customer@example.test', role: 'CUSTOMER' },
  } }))
  await page.goto('/login')
  await page.getByLabel('Email address', { exact: true }).fill('customer@example.test')
  await page.getByLabel('Password', { exact: true }).fill('safe-test-password-123')
  await page.getByRole('button', { name: /SIGN IN/i }).click()
  await expect(page).toHaveURL('/')
  await page.reload()
  await expect(page.getByRole('link', { name: 'Profile' })).toBeVisible()
})

test('profile loads in a mocked safe customer session and sign out clears it', async ({ page }) => {
  await setCustomerSession(page)
  await page.goto('/profile')
  await expect(page.getByRole('heading', { name: 'Playwright Customer' })).toBeVisible()
  await page.getByRole('button', { name: /SIGN OUT/i }).click()
  await expect(page).toHaveURL(/login/)
  await expect.poll(() => page.evaluate(() => localStorage.getItem('shringara-access-token'))).toBeNull()
})

test('admin token is redirected away from customer order history', async ({ page }) => {
  const claims = Buffer.from(JSON.stringify({ role: 'ADMIN', exp: Math.floor(Date.now() / 1000) + 3600 })).toString('base64url')
  await page.goto('/')
  await page.evaluate(value => localStorage.setItem('shringara-access-token', `e30.${value}.test`), claims)
  await page.goto('/orders')
  await expect(page).toHaveURL(/\/admin$/)
})

test('order history renders safe synthetic fixture without contacting payment APIs', async ({ page }) => {
  await setCustomerSession(page)
  await page.route('**/api/orders', route => route.fulfill({ json: [mockOrder] }))
  const paymentRequests = []
  page.on('request', request => { if (request.url().includes('/api/payments/')) paymentRequests.push(request.url()) })
  await page.goto('/orders')
  await expect(page.getByRole('heading', { name: /My orders/i })).toBeVisible()
  await expect(page.getByText('ORDER #990001')).toBeVisible()
  await expect(page.getByText('SUCCESS')).toBeVisible()
  expect(paymentRequests).toHaveLength(0)
})

test('checkout validates required delivery fields and coupon totals without payment creation', async ({ page }) => {
  await setCustomerSession(page)
  await page.route('**/api/coupons/validate', route => route.fulfill({ json: { code: 'SAFE10', subtotal: 320000, delivery: 35000, discount: 32000, amount: 323000 } }))
  await page.evaluate(value => localStorage.setItem('shringara-cart', JSON.stringify([{ ...value, quantity: 1 }])), diyaBowl)
  await page.goto('/checkout')
  await expect(page.getByRole('heading', { name: /Almost/i })).toBeVisible()
  await expect(page.getByLabel('Address line 1')).toBeVisible()
  await expect(page.locator('.checkout-summary-total')).toContainText('3,550')
  await page.getByLabel('Coupon code').fill('SAFE10')
  await page.getByRole('button', { name: 'APPLY' }).click()
  await expect(page.getByRole('status')).toContainText('Coupon SAFE10 applied.')
  await expect(page.locator('.checkout-summary-total')).toContainText('3,230')
  const valid = await page.locator('form[aria-label="Delivery address"]').evaluate(form => form.checkValidity())
  expect(valid).toBeFalsy()
  const paymentRequests = []
  page.on('request', request => { if (request.url().includes('/api/payments/')) paymentRequests.push(request.url()) })
  await page.getByRole('button', { name: 'PAY NOW' }).click()
  await expect(page.locator('.checkout-page')).toBeVisible()
  expect(paymentRequests).toHaveLength(0)
  expect(await page.evaluate(() => localStorage.getItem('shringara-pending-payment-verification'))).toBeNull()
})

test('successful standard checkout verifies the mocked payment before displaying the order and clearing the cart', async ({ page }) => {
  await page.addInitScript(() => {
    window.Razorpay = class {
      constructor(options) { this.options = options; window.__playwrightRazorpay = this }
      on() {}
      open() { this.opened = true }
    }
  })

  const createOrderResponse = {
    keyId: 'rzp_test_customer_journey', razorpayOrderId: 'order_journey_checkout',
    amount: 355000, currency: 'INR', subtotal: 320000, delivery: 35000, discount: 0,
    couponCode: null, verificationToken: 'mock-verification-token',
  }
  const orderSummary = {
    orderId: checkoutOrder.orderId, orderDate: checkoutOrder.orderDate, status: checkoutOrder.status,
    itemCount: checkoutOrder.itemCount, totalAmount: checkoutOrder.totalAmount, currency: checkoutOrder.currency,
    paymentStatus: checkoutOrder.paymentStatus,
    preview: { productId: 15, productName: 'Diya Decorative Bowl', imageUrl: diyaBowl.images[0] },
  }
  let createOrderRequest
  let verifyRequest
  let signalVerifyStarted
  let releaseVerify
  const verifyStarted = new Promise(resolve => { signalVerifyStarted = resolve })
  const verifyGate = new Promise(resolve => { releaseVerify = resolve })

  await page.route('**/api/payments/create-order', async route => {
    createOrderRequest = route.request().postDataJSON()
    await route.fulfill({ status: 201, json: createOrderResponse })
  })
  await page.route('**/api/payments/verify', async route => {
    verifyRequest = route.request().postDataJSON()
    signalVerifyStarted()
    await verifyGate
    await route.fulfill({ json: {
      status: 'SUCCESS', message: 'Order placed.', razorpayPaymentId: 'pay_journey_checkout', order: checkoutOrder,
    } })
  })
  await page.route('**/api/orders/990003', route => route.fulfill({ json: checkoutOrder }))
  await page.route('**/api/orders', route => route.fulfill({ json: [orderSummary] }))

  await setCustomerSession(page)
  await page.evaluate(product => localStorage.setItem('shringara-cart', JSON.stringify([{ ...product, quantity: 1 }])), diyaBowl)
  await page.goto('/checkout')
  await page.getByLabel('Full name').fill('Playwright Customer')
  await page.getByLabel('Phone number').fill('9876543210')
  await page.getByLabel('Address line 1').fill('1 Test Road')
  await page.getByLabel('City').fill('Mumbai')
  await page.getByLabel('Postal code').fill('400001')

  await page.getByRole('button', { name: 'PAY NOW' }).click()
  await expect.poll(() => page.evaluate(() => Boolean(window.__playwrightRazorpay?.opened))).toBe(true)
  expect(createOrderRequest).toMatchObject({ couponCode: null, items: [{ productId: 15, quantity: 1 }] })
  await expect.poll(() => page.evaluate(() => JSON.parse(localStorage.getItem('shringara-cart') || '[]').length)).toBe(1)

  await page.evaluate(() => {
    window.__playwrightRazorpay.options.handler({
      razorpay_order_id: 'order_journey_checkout',
      razorpay_payment_id: 'pay_journey_checkout',
      razorpay_signature: 'mock-signature',
    })
  })
  await verifyStarted
  expect(verifyRequest).toMatchObject({
    razorpayOrderId: 'order_journey_checkout', razorpayPaymentId: 'pay_journey_checkout',
    razorpaySignature: 'mock-signature', verificationToken: 'mock-verification-token',
  })
  await expect.poll(() => page.evaluate(() => JSON.parse(localStorage.getItem('shringara-cart') || '[]').length)).toBe(1)

  releaseVerify()
  await page.waitForURL('**/orders/990003')
  await expect(page.getByRole('heading', { name: 'Order #990003' })).toBeVisible()
  await expect(page.getByText('pay_journey_checkout')).toBeVisible()
  await expect.poll(() => page.evaluate(() => JSON.parse(localStorage.getItem('shringara-cart') || '[]').length)).toBe(0)
  await expect.poll(() => page.evaluate(() => sessionStorage.getItem('shringara-pending-payment-verification'))).toBeNull()

  await page.goto('/orders')
  await expect(page.getByText('ORDER #990003')).toBeVisible()
})

test('customer can submit a return request from a delivered order', async ({ page }) => {
  let submittedReturn
  await page.route('**/api/orders/990002', route => route.fulfill({ json: deliveredOrder }))
  await page.route('**/api/returns', async route => {
    if (route.request().method() === 'GET') return route.fulfill({ json: [] })
    submittedReturn = route.request().postDataJSON()
    await route.fulfill({ status: 201, json: {
      id: 990031, userId: 990001, orderId: 990002, orderItemId: 990021,
      quantity: 1, reason: 'Item arrived damaged.', supportingInfo: null, status: 'REQUESTED',
      rejectionReason: null, createdAt: '2026-12-27T10:00:00Z', updatedAt: '2026-12-27T10:00:00Z',
    } })
  })

  await setCustomerSession(page)
  await page.goto('/orders/990002')
  await expect(page.getByRole('heading', { name: 'Order #990002' })).toBeVisible()
  await page.getByLabel('Reason').fill('Item arrived damaged.')
  await page.getByRole('button', { name: 'SUBMIT RETURN REQUEST' }).click()

  await expect(page.getByRole('status')).toContainText('Return request submitted.')
  await expect(page.getByText('Request #990031: REQUESTED')).toBeVisible()
  expect(submittedReturn).toEqual({ orderId: 990002, orderItemId: 990021, quantity: 1, reason: 'Item arrived damaged.' })
})

test('mobile navigation opens and navigates to Shop', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/')
  await page.getByRole('button', { name: 'Open menu' }).click()
  await expect(page.getByRole('navigation', { name: 'Main navigation' })).toHaveClass(/nav-open/)
  await page.getByRole('navigation', { name: 'Main navigation' }).getByRole('link', { name: 'Shop' }).click()
  await expect(page).toHaveURL(/\/shop$/)
})

