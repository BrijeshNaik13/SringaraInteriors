import { createContext, useContext, useEffect, useMemo, useState } from 'react'

const WishlistContext = createContext(null)
const read = () => { try { return JSON.parse(localStorage.getItem('shringara-wishlist')) ?? [] } catch { return [] } }
export function WishlistProvider({ children }) {
  const [wishlist, setWishlist] = useState(read)
  useEffect(() => { localStorage.setItem('shringara-wishlist', JSON.stringify(wishlist)) }, [wishlist])
  const addToWishlist = product => setWishlist(current => current.some(item => item.id === product.id) ? current : [...current, product])
  const removeFromWishlist = id => setWishlist(current => current.filter(item => item.id !== id))
  const isInWishlist = id => wishlist.some(item => item.id === id)
  const toggleWishlist = product => isInWishlist(product.id) ? removeFromWishlist(product.id) : addToWishlist(product)
  const value = useMemo(() => ({ wishlist, setWishlist, addToWishlist, removeFromWishlist, toggleWishlist, isInWishlist }), [wishlist])
  return <WishlistContext.Provider value={value}>{children}</WishlistContext.Provider>
}
export const useWishlist = () => useContext(WishlistContext)
