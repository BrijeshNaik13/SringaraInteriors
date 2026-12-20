import { createContext, useCallback, useContext, useEffect, useState } from 'react'
import { useLocation } from 'react-router-dom'
import { getProducts } from '../services/productService.js'
import { getCategories } from '../services/categoryService.js'
import { getCollections } from '../services/collectionService.js'
import { getBanners } from '../services/storeFeatureService.js'

const CatalogContext = createContext(null)
export function CatalogProvider({ children }) {
  const location = useLocation()
  const searchParams = new URLSearchParams(location.search)
  const isCategoryDeepLink = location.pathname === '/shop' && (searchParams.has('categoryId') || searchParams.has('category'))
  const [products, setProducts] = useState([])
  const [categories, setCategories] = useState([])
  const [collections, setCollections] = useState([])
  const [banners, setBanners] = useState([])
  const [metadataLoading, setMetadataLoading] = useState(true)
  const [productsLoading, setProductsLoading] = useState(false)
  const [metadataError, setMetadataError] = useState('')
  const [productsError, setProductsError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const loading = metadataLoading || productsLoading
  const error = metadataError || productsError
  const retry = useCallback(() => {
    setMetadataError('')
    setProductsError('')
    setMetadataLoading(true)
    setProductsLoading(!isCategoryDeepLink)
    setAttempt(value => value + 1)
  }, [isCategoryDeepLink])
  useEffect(() => {
    let active = true
    setMetadataError('')
    setMetadataLoading(true)
    Promise.all([getCategories(), getCollections(), getBanners().catch(() => [])]).then(([categoryItems, collectionItems, bannerItems]) => {
      if (active) {
        setCategories(categoryItems)
        setCollections(collectionItems)
        setBanners(bannerItems)
      }
    }).catch(error => { if (active) { setCategories([]); setCollections([]); setMetadataError(error.message || 'The catalog service is unavailable. Start the MySQL-backed API and try again.') } }).finally(() => { if (active) setMetadataLoading(false) })
    return () => { active = false }
  }, [attempt])
  useEffect(() => {
    let active = true
    if (isCategoryDeepLink) {
      setProductsLoading(false)
      setProductsError('')
      return () => { active = false }
    }
    setProductsLoading(true)
    setProductsError('')
    getProducts().then(items => { if (active) setProducts(items) })
      .catch(error => { if (active) { setProducts([]); setProductsError(error.message || 'The product catalog is unavailable.') } })
      .finally(() => { if (active) setProductsLoading(false) })
    return () => { active = false }
  }, [attempt, isCategoryDeepLink])
  return <CatalogContext.Provider value={{ products, categories, collections, banners, loading, error, retry }}>{children}</CatalogContext.Provider>
}
export const useCatalog = () => useContext(CatalogContext)
