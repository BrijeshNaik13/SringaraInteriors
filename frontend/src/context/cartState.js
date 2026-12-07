function positiveQuantity(value, fallback = 1) {
  const quantity = Number(value)
  return Number.isSafeInteger(quantity) && quantity > 0 ? quantity : fallback
}

export function normalizeCartItems(items) {
  if (!Array.isArray(items)) return []
  return items.flatMap(item => {
    if (!item || item.id == null) return []
    const quantity = item.quantity == null ? 1 : Number(item.quantity)
    if (!Number.isSafeInteger(quantity) || quantity <= 0) return []
    return [{ ...item, quantity }]
  })
}

export function addCartItem(items, product, quantity = 1) {
  const amount = positiveQuantity(quantity)
  const existing = items.find(item => item.id === product.id)
  if (existing) {
    return items.map(item => item.id === product.id
      ? { ...item, quantity: positiveQuantity(item.quantity) + amount }
      : item)
  }
  return [...items, { ...product, quantity: amount }]
}

export function increaseCartItemQuantity(items, id) {
  return items.map(item => item.id === id
    ? { ...item, quantity: positiveQuantity(item.quantity) + 1 }
    : item)
}

export function decreaseCartItemQuantity(items, id) {
  return items.flatMap(item => {
    if (item.id !== id) return [item]
    const quantity = positiveQuantity(item.quantity)
    return quantity <= 1 ? [] : [{ ...item, quantity: quantity - 1 }]
  })
}

export function removeCartItem(items, id) {
  return items.filter(item => item.id !== id)
}

export function getCartTotals(items) {
  return items.reduce((totals, item) => {
    const quantity = positiveQuantity(item.quantity)
    return {
      totalItems: totals.totalItems + quantity,
      subtotal: totals.subtotal + Number(item.price || 0) * quantity,
    }
  }, { totalItems: 0, subtotal: 0 })
}
