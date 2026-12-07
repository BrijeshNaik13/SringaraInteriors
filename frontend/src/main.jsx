import React from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import App from './App.jsx'
import { CartProvider } from './context/CartContext.jsx'
import { CatalogProvider } from './context/CatalogContext.jsx'
import { WishlistProvider } from './context/WishlistContext.jsx'
import { StoreProvider } from './context/StoreContext.jsx'
import './index.css'

createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <BrowserRouter><CartProvider><WishlistProvider><CatalogProvider><StoreProvider><App /></StoreProvider></CatalogProvider></WishlistProvider></CartProvider></BrowserRouter>
  </React.StrictMode>,
)
