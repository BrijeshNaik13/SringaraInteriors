import { useEffect, useState } from 'react'
import { Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { About, AuthPage, CartPage, Collections, Home, NotFound, ProductDetails, Shop, WishlistPage } from './pages/Pages.jsx'
import ProfilePage from './pages/ProfilePage.jsx'
import CheckoutPage from './pages/CheckoutPage.jsx'
import { OrdersPage, OrderDetailsPage } from './pages/OrderPages.jsx'
import { clearAccessToken, isAuthenticated } from './services/api.js'
import { Footer, Header, Overlays } from './components/Storefront.jsx'
import AdminPage from './pages/AdminPage.jsx'
import AdminLoginPage, { AdminAccessDenied } from './pages/AdminLoginPage.jsx'
import { ForgotPasswordPage, VerifyOtpPage, ResetPasswordPage } from './pages/AuthFlowPages.jsx'
import { isAdmin } from './services/adminService.js'
import { useCatalog } from './context/CatalogContext.jsx'
import AssistantChat from './components/AssistantChat.jsx'
import NotificationsPage from './pages/NotificationsPage.jsx'

function CatalogConnectionNotice() {
  const { error, retry } = useCatalog()
  if (!error) return null
  return <div className="catalog-notice" role="alert">{error} <button className="text-link" onClick={retry}>Retry</button></div>
}

function RouteMotion({ children }) {
  const { pathname } = useLocation()
  useEffect(() => { window.scrollTo({ top: 0, behavior: 'instant' }) }, [pathname])
  return <div key={pathname} className="route-motion">{children}</div>
}

function LoadingScreen() {
  return <div className="loading-screen"><div className="loading-brand">SHRINGARA<span>INTERIORS</span></div><div className="loading-line"><i/></div><span className="loading-caption">MAKING ROOM FOR BEAUTY</span></div>
}

function ProtectedProfile() {
  useLocation()
  return isAuthenticated() ? <ProfilePage/> : <Navigate to="/login" replace/>
}

function ProtectedCheckout() {
  useLocation()
  let paymentRecoveryPending = false
  try {
    const pending = JSON.parse(sessionStorage.getItem('shringara-pending-payment-verification') || 'null')
    paymentRecoveryPending = Boolean(pending?.paymentAttemptId || pending?.orderId || pending?.response?.razorpay_order_id || pending?.order?.razorpayOrderId)
  } catch { /* Invalid recovery data falls back to normal authentication. */ }
  return paymentRecoveryPending || isAuthenticated() ? <CheckoutPage/> : <Navigate to="/login" replace/>
}

function ProtectedOrders({ children }) {
  useLocation()
  if (!isAuthenticated()) return <Navigate to="/login" replace/>
  return isAdmin() ? <Navigate to="/admin" replace/> : children
}

function ProtectedNotifications() {
  if(!isAuthenticated()) return <Navigate to="/login" replace/>
  if(isAdmin()) return <Navigate to="/admin/notifications" replace/>
  return <NotificationsPage/>
}

function ProtectedAdmin() {
  const location=useLocation(),navigate=useNavigate()
  if(!isAuthenticated()) return <Navigate to="/admin/login" replace state={{from:location}}/>
  if(!isAdmin()) return <AdminAccessDenied onSwitchAccount={()=>{clearAccessToken();navigate('/admin/login',{replace:true})}}/>
  return <AdminPage/>
}

export default function App() {
  const location=useLocation()
  const [loading,setLoading]=useState(true)
  useEffect(()=>{const timer=setTimeout(()=>setLoading(false),850);return()=>clearTimeout(timer)},[])
  if(loading) return <LoadingScreen/>
  const admin=location.pathname.startsWith('/admin')
  return <>{!admin&&<Header/>}<CatalogConnectionNotice/><RouteMotion><Routes>
    <Route path="/admin/login" element={<AdminLoginPage/>}/><Route path="/admin/*" element={<ProtectedAdmin/>}/>
    <Route path="/" element={<Home/>}/><Route path="/shop" element={<Shop/>}/><Route path="/collections" element={<Collections/>}/><Route path="/about" element={<About/>}/><Route path="/product/:id" element={<ProductDetails/>}/><Route path="/cart" element={<CartPage/>}/><Route path="/wishlist" element={<WishlistPage/>}/><Route path="/login" element={<AuthPage/>}/><Route path="/register" element={<AuthPage register/>}/><Route path="/forgot-password" element={<ForgotPasswordPage/>}/><Route path="/verify-email" element={<VerifyOtpPage/>}/><Route path="/verify-otp" element={<VerifyOtpPage/>}/><Route path="/reset-password" element={<ResetPasswordPage/>}/><Route path="/profile" element={<ProtectedProfile/>}/><Route path="/checkout" element={<ProtectedCheckout/>}/><Route path="/orders" element={<ProtectedOrders><OrdersPage/></ProtectedOrders>}/><Route path="/orders/:id" element={<ProtectedOrders><OrderDetailsPage/></ProtectedOrders>}/><Route path="/notifications" element={<ProtectedNotifications/>}/><Route path="*" element={<NotFound/>}/>
  </Routes></RouteMotion>{!admin&&<><Footer/><Overlays/><AssistantChat/></>}</>
}
