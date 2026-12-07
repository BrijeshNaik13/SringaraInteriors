import { createContext, useCallback, useContext, useEffect, useState } from 'react'
import { getProducts } from '../services/productService.js'
import { getCategories } from '../services/categoryService.js'
import { getCollections } from '../services/collectionService.js'
import { getBanners } from '../services/storeFeatureService.js'

const CatalogContext = createContext(null)
export function CatalogProvider({ children }) {
  const [products, setProducts] = useState([])
  const [categories, setCategories] = useState([])
  const [collections, setCollections] = useState([])
  const [banners, setBanners] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const retry = useCallback(() => { setError(''); setLoading(true); setAttempt(value => value + 1) }, [])
  useEffect(() => {
    let active = true
    setError('')
    Promise.all([getProducts(), getCategories(), getCollections(), getBanners().catch(() => [])]).then(([items, categoryItems, collectionItems, bannerItems]) => {
      if (active) { setProducts(items); setCategories(categoryItems); setCollections(collectionItems); setBanners(bannerItems) }
    }).catch(error => { if (active) { setProducts([]); setCategories([]); setCollections([]); setError(error.message || 'The catalog service is unavailable. Start the MySQL-backed API and try again.') } }).finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [attempt])
  return <CatalogContext.Provider value={{ products, categories, collections, banners, loading, error, retry }}>{children}</CatalogContext.Provider>
}
export const useCatalog = () => useContext(CatalogContext)
