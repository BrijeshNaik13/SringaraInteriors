import { request } from './api.js'
const normalize = product => ({ ...product, id: String(product.id), name: product.name || product.productName, price: Number(product.price), rating: Number(product.rating), stock: Number(product.stock), images: product.images?.length ? product.images : ['/product-placeholder.svg'], isNew: Boolean(product.isNew), isFeatured: Boolean(product.isFeatured) })
export async function getProducts(params = {}) {
  const query = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) if (value !== undefined && value !== null && value !== '') query.set(key, value)
  return (await request(`/products${query.size ? `?${query}` : ''}`)).map(normalize)
}
export async function getProduct(id) { return normalize(await request(`/products/${encodeURIComponent(id)}`)) }
