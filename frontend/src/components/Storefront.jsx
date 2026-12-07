import { useEffect, useState } from 'react'
import { Link, NavLink, useLocation, useNavigate } from 'react-router-dom'
import { ArrowRight, ArrowUpRight, Bell, Check, Heart, Menu, Minus, Plus, Search, ShoppingBag, Sparkles, X } from 'lucide-react'
import { money } from '../utils/format.js'
import { useStore } from '../context/StoreContext'
import { getProducts } from '../services/productService.js'
import { isAuthenticated } from '../services/api.js'
import { isAdmin } from '../services/adminService.js'
import { getUnreadNotificationCount } from '../services/storeFeatureService.js'

export function Header() {
  const location=useLocation()
  const { totalItems, wishlist, setCartOpen, setSearchOpen, settings } = useStore()
  const [scrolled, setScrolled] = useState(false)
  const [menuOpen, setMenuOpen] = useState(false)
  const [unreadCount,setUnreadCount]=useState(0)
  useEffect(() => { const onScroll = () => setScrolled(window.scrollY > 40); window.addEventListener('scroll', onScroll); return () => window.removeEventListener('scroll', onScroll) }, [])
  useEffect(() => { document.body.classList.toggle('menu-open', menuOpen); return () => document.body.classList.remove('menu-open') }, [menuOpen])
  useEffect(()=>{if(!isAuthenticated()||isAdmin()){setUnreadCount(0);return}let active=true;const refresh=()=>getUnreadNotificationCount().then(result=>{if(active)setUnreadCount(result.count||0)}).catch(()=>{});refresh();const timer=setInterval(refresh,30000);return()=>{active=false;clearInterval(timer)}},[location.pathname])
  const close = () => setMenuOpen(false)
  return <>
    <div className="announcement"><Sparkles size={13} /> {settings?.open===false?'Our store is currently closed.':`Complimentary delivery on orders over ₹${Number(settings?.freeShippingThreshold||5000).toLocaleString('en-IN')}`} <ArrowRight size={13} /></div>
    <header className={`site-header ${scrolled ? 'is-scrolled' : ''}`}>
      <Link className="brand" to="/" onClick={close} aria-label={`${settings?.storeName||'Shringara Interiors'} home`}>{settings?.logoUrl?<img className="brand-logo" src={settings.logoUrl} alt=""/>:<span className="brand-mark">s<span>i</span></span>}<span className="brand-name">{settings?.storeName||'SHRINGARA INTERIORS'}</span></Link>
      <nav className={`main-nav ${menuOpen ? 'nav-open' : ''}`} aria-label="Main navigation">
        <button className="mobile-menu-close" onClick={close} aria-label="Close menu"><X /></button>
        <NavLink to="/" onClick={close}>Home</NavLink><NavLink to="/shop" onClick={close}>Shop</NavLink><NavLink to="/collections" onClick={close}>Collections</NavLink><NavLink to="/about" onClick={close}>About</NavLink>{isAuthenticated()&&!isAdmin()&&<NavLink to="/orders" onClick={close}>My Orders</NavLink>}
        <div className="mobile-nav-note">Thoughtfully chosen. Made to be lived in.</div>
      </nav>
      <div className="header-actions">
        <button className="icon-action search-action" onClick={() => setSearchOpen(true)} aria-label="Search"><Search size={19}/><span>Search</span></button>
        <Link className="icon-action wishlist-action" to="/wishlist" aria-label={`Wishlist, ${wishlist.length} items`}><Heart size={19}/><span className="header-count">{wishlist.length}</span></Link>
        <button className="icon-action bag-action" onClick={() => setCartOpen(true)} aria-label={`Cart, ${totalItems} items`}><ShoppingBag size={19}/><span className="header-count">{totalItems}</span></button>
        {isAuthenticated()&&!isAdmin()&&<Link className="icon-action notification-action" to="/notifications" aria-label={`Notifications, ${unreadCount} unread`}><Bell size={18}/>{unreadCount>0&&<span className="header-count">{unreadCount>9?'9+':unreadCount}</span>}</Link>}
        <Link to={isAuthenticated() ? '/profile' : '/login'} className="account-link">{isAuthenticated() ? 'Profile' : 'Account'} <ArrowUpRight size={14}/></Link>
        <button className="mobile-menu-toggle" onClick={() => setMenuOpen(true)} aria-label="Open menu"><Menu/></button>
      </div>
    </header>
  </>
}

export function Footer() {
  const {settings}=useStore()
  return <footer className="site-footer">
    <div className="footer-top"><div className="footer-brand-block"><Link className="footer-brand" to="/">{settings?.storeName||'SHRINGARA INTERIORS'}</Link><p>{settings?.description||'Objects with intention. Spaces with soul.'}</p><div className="social-links">{settings?.instagramUrl&&<a href={settings.instagramUrl} aria-label="Instagram">ig</a>}{settings?.pinterestUrl&&<a href={settings.pinterestUrl} aria-label="Pinterest">p</a>}{settings?.facebookUrl&&<a href={settings.facebookUrl} aria-label="Facebook">f</a>}</div></div>
      <div className="footer-links"><h4>Explore</h4><Link to="/shop">Shop all</Link><Link to="/collections">Collections</Link><Link to="/about">Our story</Link><Link to="/wishlist">Wishlist</Link></div>
      <div className="footer-links"><h4>Good to know</h4><a href="#shipping">Shipping & delivery</a><a href="#returns">Returns & exchanges</a><a href="#care">Product care</a>{settings?.contactEmail&&<a href={`mailto:${settings.contactEmail}`}>Get in touch</a>}{settings?.contactPhone&&<a href={`tel:${settings.contactPhone}`}>{settings.contactPhone}</a>}</div>
      <div className="footer-letter"><span className="eyebrow">THE SUNDAY EDIT</span><h3>A softer kind<br/>of inbox.</h3><p>Notes on living well, delivered occasionally.</p><NewsletterForm compact/></div>
    </div>
    <div className="footer-bottom"><span>© 2026 Shringara Interiors</span><span>Designed for the way you live.</span><div><a href="#privacy">Privacy</a><a href="#terms">Terms</a></div></div>
  </footer>
}

export function NewsletterForm({ compact = false }) {
  const [email, setEmail] = useState(''); const [done, setDone] = useState(false)
  const submit = event => { event.preventDefault(); if (email.includes('@')) setDone(true) }
  return <form className={`newsletter-form ${compact ? 'compact' : ''}`} onSubmit={submit}><label className="sr-only" htmlFor={compact ? 'footer-email' : 'newsletter-email'}>Your email address</label><input id={compact ? 'footer-email' : 'newsletter-email'} type="email" required placeholder="Your email address" value={email} onChange={e=>setEmail(e.target.value)}/><button type="submit" aria-label="Subscribe">{done ? <Check/> : <ArrowRight/>}</button>{done && <span className="newsletter-success">You're on the list.</span>}</form>
}

export function ProductCard({ product, index = 0 }) {
  const { toggleWishlist, wishlist, addToCart, setQuickView } = useStore()
  const liked = wishlist.some(item => item.id === product.id)
  const badge = product.stock <= 0 ? 'OUT OF STOCK' : product.isNew ? 'NEW' : product.stock <= 3 ? 'LIMITED' : ''
  return <article className={`product-card reveal ${product.color || ''}`} style={{'--delay':`${(index%4)*75}ms`}}>
    <div className="product-media"><Link to={`/product/${product.id}`} className="product-image-link" aria-label={`View ${product.name}`}><img src={product.images[0]} alt={product.name} loading="lazy"/><img className="product-image-secondary" src={product.images[1] || product.images[0]} alt="" loading="lazy"/></Link>
      {badge && <span className="product-badge">{badge}</span>}
      <button className={`wishlist-float ${liked ? 'is-liked' : ''}`} onClick={()=>toggleWishlist(product)} aria-label={liked ? 'Remove from wishlist' : 'Add to wishlist'}><Heart size={17} fill={liked ? 'currentColor' : 'none'}/></button>
      <div className="product-hover-actions"><button onClick={()=>setQuickView(product)}>Quick view</button><button className="quick-add" disabled={product.stock<=0} onClick={()=>addToCart(product)}>Add to bag <Plus size={15}/></button></div>
    </div>
    <div className="product-info"><div><span className="product-category">{product.category}</span><Link to={`/product/${product.id}`} className="product-name">{product.name}</Link></div><span className="product-price">{money(product.price)}</span></div>
    <div className="product-rating"><span>★★★★★</span><small>{product.rating.toFixed(1)}</small></div>
  </article>
}

function CartLine({ item }) {
  const { increaseQuantity, decreaseQuantity, removeFromCart } = useStore()
  return <div className="cart-line"><Link to={`/product/${item.id}`} className="cart-line-image"><img src={item.images[0]} alt=""/></Link><div className="cart-line-info"><Link to={`/product/${item.id}`} className="cart-line-name">{item.name}</Link><span className="cart-line-category">{item.category}</span><div className="quantity-control compact-quantity"><button onClick={()=>decreaseQuantity(item.id)} aria-label="Decrease quantity"><Minus size={13}/></button><span>{item.quantity}</span><button onClick={()=>increaseQuantity(item.id)} aria-label="Increase quantity"><Plus size={13}/></button></div></div><div className="cart-line-end"><b>{money(item.price * item.quantity)}</b><button className="remove-line" onClick={()=>removeFromCart(item.id)}>Remove</button></div></div>
}

export function Overlays() {
  const { cart, totalItems, subtotal, shipping, total, cartOpen, setCartOpen, searchOpen, setSearchOpen, quickView, setQuickView, toast, addToCart, settings } = useStore()
  const [query, setQuery] = useState('')
  const [matches, setMatches] = useState([])
  const [searchError, setSearchError] = useState('')
  const navigate = useNavigate()
  useEffect(() => { document.body.classList.toggle('overlay-open', cartOpen || searchOpen || !!quickView); return () => document.body.classList.remove('overlay-open') }, [cartOpen, searchOpen, quickView])
  useEffect(() => { const key = e => { if (e.key === 'Escape') { setCartOpen(false); setSearchOpen(false); setQuickView(null) } }; window.addEventListener('keydown',key); return ()=>window.removeEventListener('keydown',key) }, [setCartOpen,setSearchOpen,setQuickView])
  useEffect(() => {
    if (!query.trim()) { setMatches([]); setSearchError(''); return }
    let active = true
    const timer = setTimeout(() => getProducts({ q: query, sort: 'featured' }).then(items => { if (active) { setMatches(items.slice(0,5)); setSearchError('') } }).catch(error => { if (active) { setMatches([]); setSearchError(error.message || 'Search is unavailable.') } }), 180)
    return () => { active = false; clearTimeout(timer) }
  }, [query])
  const submitSearch = e => { e?.preventDefault(); setSearchOpen(false); navigate(`/shop${query ? `?q=${encodeURIComponent(query)}` : ''}`) }
  return <>
    {cartOpen && <div className="overlay-scrim" onMouseDown={e=>e.target===e.currentTarget&&setCartOpen(false)}><aside className="cart-drawer" role="dialog" aria-modal="true" aria-label="Your shopping bag"><div className="drawer-heading"><div><span className="eyebrow">YOUR SELECTION</span><h2>Your bag <span>({totalItems})</span></h2></div><button className="close-button" onClick={()=>setCartOpen(false)} aria-label="Close cart"><X/></button></div>
      {cart.length ? <><div className="cart-lines">{cart.map(item=><CartLine key={item.id} item={item}/>)}</div><div className="drawer-summary"><div className="shipping-note"><Sparkles size={16}/>{shipping===0?'Complimentary delivery on us.':`Add ${money(Math.max(0,Number(settings?.freeShippingThreshold||0)-subtotal))} for complimentary delivery.`}</div><div className="summary-row"><span>Subtotal</span><span>{money(subtotal)}</span></div><div className="summary-row"><span>Delivery</span><span>{shipping===0?'Complimentary':money(shipping)}</span></div><div className="summary-row summary-total"><span>Total</span><span>{money(total)}</span></div><button className="button button-dark button-full" onClick={()=>{setCartOpen(false);navigate('/cart')}}>VIEW YOUR BAG <ArrowRight size={16}/></button><button className="text-link center-link" onClick={()=>setCartOpen(false)}>Continue exploring</button></div></> : <EmptyState type="cart" onAction={()=>{setCartOpen(false);navigate('/shop')}} compact/>}</aside></div>}
    {searchOpen && <div className="search-overlay" onMouseDown={e=>e.target===e.currentTarget&&setSearchOpen(false)}><button className="search-close" onClick={()=>setSearchOpen(false)} aria-label="Close search"><X/></button><div className="search-inner"><span className="eyebrow">FIND YOUR SOMETHING</span><form className="big-search" onSubmit={submitSearch}><Search/><input autoFocus placeholder="What are you looking for?" value={query} onChange={e=>setQuery(e.target.value)}/><button aria-label="Search"><ArrowRight/></button></form>{query ? <div className="search-results"><span className="eyebrow">{matches.length ? 'SUGGESTED FOR YOU' : 'A LITTLE TOO QUIET'}</span>{searchError&&<p role="alert">{searchError}</p>}{matches.length ? matches.map(p=><Link to={`/product/${p.id}`} key={p.id} onClick={()=>setSearchOpen(false)} className="search-result"><img src={p.images[0]} alt=""/><span>{p.name}<small>{p.category}</small></span><b>{money(p.price)}</b><ArrowUpRight size={16}/></Link>) : !searchError&&<p>No pieces found. Try “lighting” or “chair”.</p>}<button className="text-link" onClick={submitSearch}>See all results <ArrowRight size={15}/></button></div> : <div className="popular-searches"><span className="eyebrow">POPULAR RIGHT NOW</span><div>{['lounge chair','ceramic','lighting','warm wood'].map(term=><button key={term} onClick={()=>setQuery(term)}>{term}<ArrowUpRight size={13}/></button>)}</div></div>}</div></div>}
    {quickView && <div className="overlay-scrim quickview-scrim" onMouseDown={e=>e.target===e.currentTarget&&setQuickView(null)}><section className="quickview-modal" role="dialog" aria-modal="true" aria-label={`Quick view: ${quickView.name}`}><button className="close-button quickview-close" onClick={()=>setQuickView(null)} aria-label="Close quick view"><X/></button><div className="quickview-image"><img src={quickView.images[0]} alt={quickView.name}/><span className="quickview-image-label">A PIECE TO KEEP</span></div><div className="quickview-details"><span className="eyebrow">{quickView.category}</span><h2>{quickView.name}</h2><div className="quick-rating"><span>★★★★★</span> {quickView.rating} <small>· considered lovely by our customers</small></div><p className="quick-price">{money(quickView.price)}</p><p>{quickView.description}</p><div className="quick-material"><span>MATERIAL</span><b>{quickView.material}</b></div><div className="quickview-buttons"><button className="button button-dark" disabled={quickView.stock<=0} onClick={()=>{if(addToCart(quickView))setQuickView(null)}}>ADD TO BAG <ArrowRight size={16}/></button><Link className="button button-outline" to={`/product/${quickView.id}`} onClick={()=>setQuickView(null)}>VIEW DETAILS</Link></div><span className="stock-note">{quickView.stock>0?`${quickView.stock} pieces in stock and ready to find a home`:'Currently out of stock'}</span></div></section></div>}
    {toast && <div className="toast"><span className="toast-check"><Check size={15}/></span>{toast}<button onClick={()=>{}} aria-label="Dismiss notification"><X size={14}/></button></div>}
  </>
}

export function EmptyState({ type='cart', onAction, compact=false }) {
  const wishlist = type==='wishlist'; const search=type==='search'; const order=type==='orders'
  return <div className={`empty-state ${compact?'empty-compact':''}`}><div className="empty-orb"><span>{wishlist?'♡':search?'⌕':order?'✳':'✳'}</span></div><span className="eyebrow">{wishlist?'A SPACE FOR SOMETHING SPECIAL':search?'NOT FOUND':order?'YOUR STORY STARTS HERE':'A FRESH START'}</span><h2>{wishlist?'Your wishlist is waiting for something beautiful.':search?'No pieces found.':'Your bag is taking a little breather.'}</h2><p>{wishlist?'Save the pieces you love and come back when the moment feels right.':search?'Try another word, or explore our thoughtful collection.':'The good things are just around the corner.'}</p>{onAction&&<button className="button button-dark" onClick={onAction}>{wishlist||search?'EXPLORE THE COLLECTION':'FIND YOUR SOMETHING'} <ArrowRight size={16}/></button>}</div>
}

export function Breadcrumb({ items=[] }) { return <div className="breadcrumb"><Link to="/">Home</Link>{items.map((item,i)=><span key={`${item.label}-${i}`}><span className="crumb-slash">/</span>{item.to?<Link to={item.to}>{item.label}</Link>:<span>{item.label}</span>}</span>)}</div> }

export function SectionHeading({ eyebrow, title, italic, copy, link, linkTo='/shop', center=false }) {
  return <div className={`section-heading ${center?'heading-center':''}`}><div><span className="eyebrow">{eyebrow}</span><h2>{title} {italic&&<em>{italic}</em>}</h2>{copy&&<p>{copy}</p>}</div>{link&&<Link className="text-link" to={linkTo}>{link}<ArrowRight size={16}/></Link>}</div>
}
