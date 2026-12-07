import { createContext, useContext, useEffect, useMemo, useState } from 'react'
import { addCartItem, decreaseCartItemQuantity, getCartTotals, increaseCartItemQuantity, normalizeCartItems, removeCartItem } from './cartState.js'
import { request } from '../services/api.js'

const CartContext = createContext(null)
const read = () => { try { return normalizeCartItems(JSON.parse(localStorage.getItem('shringara-cart')) ?? []) } catch { return [] } }
export function CartProvider({ children }) {
  const [cart, setCart] = useState(read)
  const [settings,setSettings]=useState(null)
  useEffect(()=>{let active=true;request('/store-settings').then(value=>{if(active)setSettings(value)}).catch(()=>{});return()=>{active=false}},[])
  useEffect(() => { localStorage.setItem('shringara-cart', JSON.stringify(cart)) }, [cart])
  const addToCart = (product, quantity = 1) => setCart(current => addCartItem(current, product, quantity))
  const removeFromCart = id => setCart(current => removeCartItem(current, id))
  const increaseQuantity = id => setCart(current => increaseCartItemQuantity(current, id))
  const decreaseQuantity = id => setCart(current => decreaseCartItemQuantity(current, id))
  const clearCart = () => setCart([])
  const { totalItems, subtotal } = getCartTotals(cart)
  const shipping = subtotal === 0 || (settings&&subtotal >= Number(settings.freeShippingThreshold)) ? 0 : Number(settings?.shippingCharge||0)
  const total = subtotal + shipping
  const getCartTotal = () => total
  const value = useMemo(() => ({ cart, setCart, addToCart, removeFromCart, increaseQuantity, decreaseQuantity, clearCart, totalItems, subtotal, shipping, total, getCartTotal, settings }), [cart, totalItems, subtotal, shipping, total,settings])
  return <CartContext.Provider value={value}>{children}</CartContext.Provider>
}
export const useCart = () => useContext(CartContext)
