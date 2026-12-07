import { createContext, useContext, useEffect, useMemo, useState } from 'react'
import { useCart } from './CartContext.jsx'
import { useWishlist } from './WishlistContext.jsx'

const StoreContext = createContext(null)
export function StoreProvider({ children }) {
  const cartState = useCart(); const wishlistState = useWishlist()
  const [cartOpen, setCartOpen] = useState(false); const [searchOpen, setSearchOpen] = useState(false); const [quickView, setQuickView] = useState(null); const [toast, setToast] = useState('')
  useEffect(() => { if (!toast) return; const timer = setTimeout(() => setToast(''), 2600); return () => clearTimeout(timer) }, [toast])
  const addToCart = (product, quantity = 1, open = true) => {
    const stock = Number(product.stock)
    if (Number.isFinite(stock) && stock <= 0) { setToast('This piece is currently out of stock.'); return false }
    const alreadyInCart = cartState.cart.find(item => item.id === product.id)?.quantity || 0
    const allowed = Number.isFinite(stock) ? Math.min(Number(quantity) || 1, Math.max(0, stock - alreadyInCart)) : quantity
    if (allowed <= 0) { setToast(`Only ${stock} available for this piece.`); return false }
    cartState.addToCart(product, allowed)
    setToast(allowed < quantity ? `Cart limited to ${stock} total pieces.` : 'Added to your cart.')
    if (open) setCartOpen(true)
    return true
  }
  const increaseQuantity = id => { const item=cartState.cart.find(row=>row.id===id); if(item&&Number.isFinite(Number(item.stock))&&item.quantity>=Number(item.stock)){setToast(`Only ${item.stock} available for this piece.`);return} cartState.increaseQuantity(id) }
  const addToWishlist = product => { wishlistState.addToWishlist(product); setToast('Added to wishlist.') }
  const removeFromWishlist = id => { wishlistState.removeFromWishlist(id); setToast('Removed from wishlist.') }
  const toggleWishlist = product => wishlistState.isInWishlist(product.id) ? removeFromWishlist(product.id) : addToWishlist(product)
  const value = useMemo(() => ({ ...cartState, increaseQuantity, ...wishlistState, cartOpen, setCartOpen, searchOpen, setSearchOpen, quickView, setQuickView, toast, setToast, addToCart, addToWishlist, removeFromWishlist, toggleWishlist }), [cartState, wishlistState, cartOpen, searchOpen, quickView, toast])
  return <StoreContext.Provider value={value}>{children}</StoreContext.Provider>
}
export const useStore = () => useContext(StoreContext)
