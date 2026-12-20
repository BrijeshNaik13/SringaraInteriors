import { test, expect } from '@playwright/test'

const categoryTree = [
  { id: 1, name: 'Furniture', productCount: 0, subcategories: [] },
  { id: 2, name: 'Lighting', productCount: 0, subcategories: [] },
  { id: 15, name: 'Décor & Accessories', productCount: 3, subcategories: [
    { id: 4, name: 'Decorative Accessories', parentCategoryId: 15, productCount: 2, subcategories: [] },
    { id: 62, name: 'Candle Holders', parentCategoryId: 15, productCount: 1, subcategories: [] },
  ] },
  { id: 16, name: 'Wall Décor & Art', productCount: 0, subcategories: [] },
  { id: 5, name: 'Rugs & Textiles', productCount: 0, subcategories: [] },
  { id: 19, name: 'Mirrors', productCount: 0, subcategories: [] },
  { id: 18, name: 'Plants & Planters', productCount: 0, subcategories: [] },
  { id: 24, name: 'Candles & Home Fragrance', productCount: 1, subcategories: [
    { id: 147, name: 'Candle Holders', parentCategoryId: 24, productCount: 1, subcategories: [] },
  ] },
  { id: 17, name: 'Fans & Air', productCount: 6, subcategories: [
    { id: 89, name: 'Ceiling Fans', parentCategoryId: 17, productCount: 1, subcategories: [] },
    { id: 90, name: 'Decorative Ceiling Fans', parentCategoryId: 17, productCount: 1, subcategories: [] },
    { id: 91, name: 'Smart Fans', parentCategoryId: 17, productCount: 1, subcategories: [] },
    { id: 92, name: 'Wall Fans', parentCategoryId: 17, productCount: 1, subcategories: [] },
    { id: 93, name: 'Table Fans', parentCategoryId: 17, productCount: 1, subcategories: [] },
    { id: 94, name: 'Tower Fans', parentCategoryId: 17, productCount: 1, subcategories: [] },
  ] },
]

const products = [89, 90, 91, 92, 93, 94].map((categoryId, index) => ({
  id: index + 1, name: `Fan ${index + 1}`, categoryId, category: categoryTree[8].subcategories[index].name,
  price: 1000 + index * 100, rating: 4, stock: 5, images: ['/product-placeholder.svg'], isNew: index === 1, isFeatured: index === 0,
}))
products.push({ id: 7, name: 'Decorative Bowl', categoryId: 4, category: 'Decorative Accessories', price: 2500,
  rating: 4, stock: 5, images: ['/product-placeholder.svg'], isNew: false, isFeatured: false })
products.push({ id: 8, name: 'Décor Candle Holder', categoryId: 62, category: 'Candle Holders', price: 1800,
  rating: 4, stock: 5, images: ['/product-placeholder.svg'], isNew: false, isFeatured: false })

async function mockCatalog(page, { categoryGate } = {}) {
  await page.route('**/api/**', async route => {
    const url = new URL(route.request().url())
    if (url.pathname.endsWith('/categories')) {
      if (categoryGate) await categoryGate
      return route.fulfill({ json: categoryTree })
    }
    if (url.pathname.endsWith('/products')) {
      const categoryId = url.searchParams.get('categoryId')
      let matching
      if (categoryId === '17' && url.searchParams.get('includeDescendants') === 'true') {
        const descendantIds = new Set(categoryTree.find(item => String(item.id) === categoryId).subcategories.map(item => item.id))
        matching = products.filter(item => descendantIds.has(item.categoryId))
      }
      else if (categoryId) matching = products.filter(item => String(item.categoryId) === categoryId)
      else matching = products
      return route.fulfill({ json: matching })
    }
    if (url.pathname.endsWith('/collections') || url.pathname.endsWith('/banners')) return route.fulfill({ json: [] })
    if (url.pathname.endsWith('/store-settings')) return route.fulfill({ json: {
      storeName: 'Shringara Interiors', deliveryCharge: 350, freeShippingThreshold: 5000,
    } })
    return route.fulfill({ json: {} })
  })
}

test('homepage shows only the eight curated parent categories and links by ID', async ({ page }) => {
  const unfilteredProductRequests = []
  page.on('request', request => {
    const url = new URL(request.url())
    if (url.pathname.endsWith('/products') && !url.searchParams.has('categoryId')) unfilteredProductRequests.push(url)
  })
  await mockCatalog(page)
  await page.goto('/')
  await expect(page.locator('.home-product-grid .product-card')).toHaveCount(1)
  expect(unfilteredProductRequests.length).toBeGreaterThan(0)
  const tiles = page.locator('.category-grid .category-tile')
  await expect(tiles).toHaveCount(8)
  const expectedIds = ['1', '2', '15', '16', '5', '19', '18', '24']
  for (let index = 0; index < expectedIds.length; index += 1) {
    await expect(tiles.nth(index)).toHaveAttribute('href', `/shop?categoryId=${expectedIds[index]}`)
  }
})

test('normal Shop navigation uses the shared catalogue without a duplicate Shop product request', async ({ page }) => {
  const unfilteredProductRequests = []
  page.on('request', request => {
    const url = new URL(request.url())
    if (url.pathname.endsWith('/products') && !url.searchParams.has('categoryId')) unfilteredProductRequests.push(url)
  })
  await mockCatalog(page)
  await page.goto('/shop')
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(8)
  expect(unfilteredProductRequests.length).toBeGreaterThan(0)
  expect(unfilteredProductRequests.length).toBeLessThanOrEqual(2)
})

test('Shop recursively expands parent categories and parent selection includes descendants', async ({ page }) => {
  await mockCatalog(page)
  await page.goto('/shop')
  const request = page.waitForRequest(request => request.url().includes('/api/products?') && new URL(request.url()).searchParams.get('categoryId') === '17')
  await page.getByRole('button', { name: /Fans & Air 6/ }).click()
  const productRequest = await request
  expect(new URL(productRequest.url()).searchParams.get('includeDescendants')).toBe('true')
  await expect(page).toHaveURL(/categoryId=17/)
  await expect(page.getByRole('button', { name: /Fans & Air 6/ })).toHaveClass(/selected/)
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(6)
  await page.getByRole('button', { name: 'Expand Fans & Air subcategories' }).click()
  await expect(page.getByRole('button', { name: 'Collapse Fans & Air subcategories' })).toBeVisible()
  await expect(page.getByRole('button', { name: /^Ceiling Fans/ })).toBeVisible()
})

test('direct category ID deep link makes no product request before categories resolve', async ({ page }) => {
  const productRequests = []
  let resolveCategories
  const categoryGate = new Promise(resolve => { resolveCategories = resolve })
  page.on('request', request => {
    const url = new URL(request.url())
    if (url.pathname.endsWith('/products')) productRequests.push(url)
  })
  await mockCatalog(page, { categoryGate })
  await page.goto('/shop?categoryId=17', { waitUntil: 'commit' })
  await expect(page.getByRole('status')).toContainText('Finding the requested category')
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(0)
  expect(productRequests).toHaveLength(0)
  resolveCategories()
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(6)
  expect(productRequests).toHaveLength(1)
  expect(productRequests[0].searchParams.get('categoryId')).toBe('17')
  expect(productRequests[0].searchParams.get('includeDescendants')).toBe('true')
})

test('selecting a child uses its ID and filters only that child', async ({ page }) => {
  await mockCatalog(page)
  await page.goto('/shop')
  await page.getByRole('button', { name: 'Expand Fans & Air subcategories' }).click()
  const request = page.waitForRequest(request => request.url().includes('/api/products?') && new URL(request.url()).searchParams.get('categoryId') === '89')
  await page.getByRole('button', { name: /^Ceiling Fans/ }).click()
  const productRequest = await request
  expect(new URL(productRequest.url()).searchParams.get('includeDescendants')).toBe('false')
  await expect(page).toHaveURL(/categoryId=89/)
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(1)
  await expect(page.locator('.shop-grid')).toContainText('Fan 1')
  await expect(page.locator('.shop-grid')).not.toContainText('Fan 2')
  await page.goBack()
  await expect(page).toHaveURL(/\/shop$/)
  await page.goForward()
  await expect(page).toHaveURL(/categoryId=89/)
  await expect(page.getByRole('button', { name: /^Ceiling Fans/ })).toHaveClass(/selected/)
  await page.goto('/shop?categoryId=89')
  await expect(page.getByRole('button', { name: /^Ceiling Fans/ })).toHaveClass(/selected/)
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(1)
})

test('legacy category-name URLs resolve and canonicalize to category IDs', async ({ page }) => {
  await mockCatalog(page)
  await page.goto('/shop?category=Decorative%20Accessories')
  await expect(page).toHaveURL(/categoryId=4/)
  await expect(page.locator('.shop-toolbar')).toContainText('Home Accessories')
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(1)
})

test('ambiguous legacy category names show a selection message instead of all products', async ({ page }) => {
  const categoryRequests = []
  page.on('request', request => {
    const url = new URL(request.url())
    if (url.pathname.endsWith('/products') && url.searchParams.has('categoryId')) categoryRequests.push(url)
  })
  await mockCatalog(page)
  await page.goto('/shop?category=Candle%20Holders')
  await expect(page.getByRole('alert')).toContainText('Several categories are named “Candle Holders”')
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(0)
  expect(categoryRequests).toHaveLength(0)
})

test('invalid category IDs show a clear empty state and do not request all products for the Shop grid', async ({ page }) => {
  const categoryRequests = []
  page.on('request', request => {
    const url = new URL(request.url())
    if (url.pathname.endsWith('/products') && url.searchParams.has('categoryId')) categoryRequests.push(url)
  })
  await mockCatalog(page)
  await page.goto('/shop?categoryId=9999')
  await expect(page.getByRole('alert')).toContainText('Category ID 9999 was not found.')
  await expect(page.locator('.shop-grid .product-card')).toHaveCount(0)
  expect(categoryRequests).toHaveLength(0)
})
