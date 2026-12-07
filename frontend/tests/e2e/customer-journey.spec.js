import { test, expect } from '@playwright/test'

const productId = '15' // Existing low-priced catalogue product; browser actions only change local storage.
const apiBase = `${process.env.PLAYWRIGHT_BACKEND_ORIGIN || 'http://127.0.0.1:8080'}/api`
const mockProfile = { name: 'Playwright Customer', email: 'customer@example.test', role: 'CUSTOMER', status: 'ACTIVE' }
const mockOrder = {
  orderId: 990001, orderDate: '2026-12-01T10:00:00Z', status: 'PROCESSING', paymentStatus: 'SUCCESS',
  totalAmount: 3550, currency: 'INR', itemCount: 1,
  preview: { productName: 'Test Cushion', imageUrl: '/product-placeholder.svg' },
}

async function setCustomerSession(page) {
  await page.addInitScript(() => localStorage.setItem('shringara-access-token', 'playwright-safe-test-token'))
  await page.route('**/api/auth/me', route => route.fulfill({ json: mockProfile }))
  await page.route('**/api/notifications/unread-count', route => route.fulfill({ json: { count: 0 } }))
  await page.goto('/')
  await page.evaluate(() => localStorage.setItem('shringara-access-token', 'playwright-safe-test-token'))
}

test('home loads products and categories from backend APIs', async ({ page }) => {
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
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(2)
  await page.getByLabel('Maximum price').fill('15000')
  await page.getByLabel('In stock').check()
  await page.getByLabel('Sort by').selectOption('low')
  await expect(page.locator('.shop-grid .product-card').first()).toBeVisible()
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(2)
  await expect(page.locator('.shop-grid .product-card').first()).toContainText('Diya Decorative Bowl')
})

test('product details load backend product image and add to wishlist', async ({ page }) => {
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
  const item = await page.request.get(`${apiBase}/products/15`)
  const product = await item.json()
  await page.evaluate(value => localStorage.setItem('shringara-cart', JSON.stringify([{ ...value, quantity: 1 }])), product)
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
  await expect(page.getByRole('alert')).toContainText('Invalid email or password.')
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
  await page.route('**/api/payments/**', route => route.fulfill({ status: 500, json: { message: 'Payment APIs must not be called in this test.' } }))
  const productResponse = await page.request.get(`${apiBase}/products/15`)
  const product = await productResponse.json()
  await page.evaluate(value => localStorage.setItem('shringara-cart', JSON.stringify([{ ...value, quantity: 1 }])), product)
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

test('mobile navigation opens and navigates to Shop', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/')
  await page.getByRole('button', { name: 'Open menu' }).click()
  await expect(page.getByRole('navigation', { name: 'Main navigation' })).toHaveClass(/nav-open/)
  await page.getByRole('navigation', { name: 'Main navigation' }).getByRole('link', { name: 'Shop' }).click()
  await expect(page).toHaveURL(/\/shop$/)
})

