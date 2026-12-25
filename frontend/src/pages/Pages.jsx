import { useEffect, useState } from 'react'
import { Link, Navigate, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { ArrowDown, ArrowLeft, ArrowRight, ArrowUpRight, Check, ChevronDown, Heart, Minus, Plus, SlidersHorizontal, X } from 'lucide-react'
import { money } from '../utils/format.js'
import { useStore } from '../context/StoreContext'
import { useCatalog } from '../context/CatalogContext.jsx'
import { login as loginAccount, logout, register as registerAccount } from '../services/authService.js'
import { isAuthenticated } from '../services/api.js'
import { isAdmin } from '../services/adminService.js'
import { getProduct, getProducts } from '../services/productService.js'
import { getProductReviews, submitProductReview } from '../services/storeFeatureService.js'
import { Breadcrumb, EmptyState, NewsletterForm, ProductCard, SectionHeading } from '../components/Storefront'

const FEATURED_CATEGORY_NAMES = [
  'Furniture',
  'Lighting',
  'Décor & Accessories',
  'Wall Décor & Art',
  'Rugs & Textiles',
  'Mirrors',
  'Plants & Planters',
  'Candles & Home Fragrance',
]

function flattenCategories(categories, result = []) {
  for (const category of categories || []) {
    result.push(category)
    flattenCategories(category.subcategories, result)
  }
  return result
}

function categoryLabel(category) {
  return category.name === 'Decorative Accessories' ? 'Home Accessories' : category.name
}

function CategoryNavigation({ categories, selectedId, onSelect, expandedIds, onToggle, level = 0 }) {
  return <div className={level ? 'category-nav-children' : 'category-nav-tree'}>
    {categories.map(item => {
      const id = String(item.id)
      const children = item.subcategories || []
      const expanded = expandedIds.has(id)
      return <div className="category-nav-branch" key={id}>
        <div className={`category-nav-row ${level ? 'is-child' : 'is-parent'}`}>
          <button type="button" className={`filter-option ${String(selectedId) === id ? 'selected' : ''}`} style={{ paddingLeft: `${8 + level * 14}px` }} onClick={() => onSelect(id)} aria-current={String(selectedId) === id ? 'true' : undefined}>
            <span>{categoryLabel(item)}</span><span>{item.productCount ?? 0}</span>
          </button>
          {children.length > 0 && <button type="button" className="category-nav-toggle" onClick={() => onToggle(id)} aria-label={`${expanded ? 'Collapse' : 'Expand'} ${item.name} subcategories`} aria-expanded={expanded}><ChevronDown size={14}/></button>}
        </div>
        {children.length > 0 && expanded && <CategoryNavigation categories={children} selectedId={selectedId} onSelect={onSelect} expandedIds={expandedIds} onToggle={onToggle} level={level + 1}/>}
      </div>
    })}
  </div>
}

export function Home() {
  const { products: catalogProducts, categories, collections, banners, loading: catalogLoading } = useCatalog()
  const { setSearchOpen } = useStore()
  const featured = catalogProducts.filter(p=>p.isFeatured).slice(0,4)
  const arrivals = catalogProducts.filter(p=>p.isNew).slice(0,4)
  const featuredCategories = FEATURED_CATEGORY_NAMES.map(name => categories.find(category => category.name === name && category.parentCategoryId == null)).filter(Boolean)
  const heroProduct = featured[0] || catalogProducts[0]
  const [testimonial,setTestimonial] = useState(0)
  const [bannerIndex,setBannerIndex] = useState(0)
  useEffect(()=>{ if(banners.length<2)return;const timer=setInterval(()=>setBannerIndex(value=>(value+1)%banners.length),6500);return()=>clearInterval(timer) },[banners.length])
  const quotes = [
    ['Ã¢â‚¬Å“Every piece changed the character of my living room. The chair is somehow the first thing everyone notices.Ã¢â‚¬Â','Ananya R.','Mumbai'],
    ['Ã¢â‚¬Å“The details, the material, the way it arrived Ã¢â‚¬â€ it all felt considered. My home finally feels like me.Ã¢â‚¬Â','Mira S.','Bengaluru'],
    ['Ã¢â‚¬Å“A little warmth, a little colour, and suddenly the room makes sense. I keep finding new favourites.Ã¢â‚¬Â','Rhea K.','Pune'],
  ]
  const moveHero = e => { const r=e.currentTarget.getBoundingClientRect();e.currentTarget.style.setProperty('--mx',`${(e.clientX-r.left-r.width/2)/35}px`);e.currentTarget.style.setProperty('--my',`${(e.clientY-r.top-r.height/2)/35}px`) }
  const resetHero = e => { e.currentTarget.style.setProperty('--mx','0px');e.currentTarget.style.setProperty('--my','0px') }
  return <main>
    <section className="hero" onMouseMove={moveHero} onMouseLeave={resetHero}>
      <div className="hero-art"><div className="hero-orb orb-one"/><div className="hero-orb orb-two"/><div className="hero-grid"/><div className="hero-image-wrap"><img className="hero-image" src="https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=1500&q=90" alt="Sunlit living room layered with warm textures and considered design"/><div className="hero-image-tint"/></div>
        <div className="hero-floating-note"><span className="note-star">Ã¢Å“Â³</span><div><small>A NOTE ON LIVING</small><strong>Make room<br/>for feeling.</strong></div><ArrowUpRight size={17}/></div>
        {heroProduct&&<div className="hero-mini-card"><div className="mini-product-image"><img src={heroProduct.images[0]} alt={heroProduct.name}/></div><div><small>THE ONE TO KEEP</small><strong>{heroProduct.name}</strong><span>{money(heroProduct.price)}</span></div><Link to={`/product/${heroProduct.id}`} aria-label={`Explore ${heroProduct.name}`}><ArrowUpRight size={15}/></Link></div>}
        <div className="hero-stamp"><span>DESIGNED</span><b>WITH</b><span>INTENTION</span><i>Ã¢Å“Â³</i></div>
      </div>
      <div className="hero-content"><span className="eyebrow hero-eyebrow"><i/> THE ART OF BEAUTIFUL LIVING</span><h1>Design Your<br/>Space. Define<br/><em>Your Elegance.</em></h1><p>Curated pieces with a point of view Ã¢â‚¬â€ made to turn the everyday into somewhere extraordinary.</p><div className="hero-buttons"><Link to="/collections" className="button button-dark">EXPLORE COLLECTION <ArrowRight size={16}/></Link><Link to="/shop" className="circle-link" aria-label="Shop now"><span>SHOP NOW</span><ArrowDown size={16}/></Link></div><div className="hero-caption"><span>01 Ã¢â‚¬â€ 05</span><span>Objects with intention / spaces with soul</span></div></div>
      <div className="hero-side-index">SHRINGARA <span>Ã¢â‚¬â€</span> EST. WITH FEELING</div>
    </section>

    {banners.length>0&&<section className="campaign-banner-section section-pad" aria-label="Store announcements"><article className="campaign-banner" key={banners[bannerIndex%banners.length].id}><img src={banners[bannerIndex%banners.length].imageUrl} alt="" loading="lazy" onError={event=>{event.currentTarget.src='/product-placeholder.svg'}}/><div className="campaign-banner-shade"/><div className="campaign-banner-copy"><span className="eyebrow">THE SHRINGARA EDIT</span><h2>{banners[bannerIndex%banners.length].title}</h2>{banners[bannerIndex%banners.length].subtitle&&<p>{banners[bannerIndex%banners.length].subtitle}</p>}{banners[bannerIndex%banners.length].destinationUrl.startsWith('/')?<Link className="button button-light" to={banners[bannerIndex%banners.length].destinationUrl}>{banners[bannerIndex%banners.length].buttonText} <ArrowRight size={15}/></Link>:<a className="button button-light" href={banners[bannerIndex%banners.length].destinationUrl} target="_blank" rel="noreferrer">{banners[bannerIndex%banners.length].buttonText} <ArrowUpRight size={15}/></a>}</div><span className="campaign-banner-count">{String(bannerIndex+1).padStart(2,'0')} / {String(banners.length).padStart(2,'0')}</span></article></section>}

    <section className="category-section section-pad"><div className="category-header"><div><span className="eyebrow">A WORLD OF THINGS TO LOVE</span><h2>Explore Your <em>World.</em></h2></div><p>Thoughtful pieces for every corner, every mood, every version of home.</p></div>{catalogLoading?<p className="catalog-notice">Finding your categoriesÃ¢â‚¬Â¦</p>:<div className="category-grid">{featuredCategories.map((cat,i)=><Link key={cat.id} to={`/shop?categoryId=${cat.id}`} className={`category-tile ${['cat-large','cat-tall','cat-small','cat-small','cat-small','cat-small'][i%6]} cat-${i}`}><img src={cat.imageUrl} alt={cat.name} loading="lazy"/><div className="category-tile-shade"/><div className="category-copy"><span>{cat.productCount} {cat.productCount===1?'piece':'pieces'}</span><h3>{categoryLabel(cat)}</h3><ArrowUpRight size={19}/></div><span className="category-index">{String(i+1).padStart(2,'0')}</span></Link>)}</div>}</section>

    {collections[0]&&<section className="collection-feature section-pad"><div className="collection-feature-image"><img src={collections[0].imageUrl} alt={`${collections[0].name} collection`} loading="lazy"/><span className="image-caption">THE {collections[0].name.toUpperCase()} EDIT / SHRINGARA</span></div><div className="collection-feature-panel"><span className="eyebrow">A COLLECTION WITH CHARACTER</span><span className="collection-big-number">{String(collections[0].displayOrder).padStart(2,'0')}</span><h2>{collections[0].name}</h2><p>{collections[0].description}</p><Link to="/collections" className="button button-light">EXPLORE THE EDIT <ArrowRight size={16}/></Link><span className="panel-handwritten">Made to stay.</span></div></section>}

    <section className="trending-section section-pad"><SectionHeading eyebrow="THE PIECES EVERYONE'S NOTICING" title="Currently " italic="coveted." copy="A few good things, chosen with care and already finding their way home." link="Shop all pieces"/><div className="product-grid home-product-grid">{featured.map((p,i)=><ProductCard key={p.id} product={p} index={i}/>)}</div><Link className="mobile-view-all" to="/shop">VIEW THE WHOLE COLLECTION <ArrowRight size={15}/></Link></section>

    <section className="manifesto"><img src="https://images.unsplash.com/photo-1616486338812-3dadae4b4ace?auto=format&fit=crop&w=1800&q=85" alt="Calm, light-filled home with rich textures" loading="lazy"/><div className="manifesto-overlay"/><div className="manifesto-content"><span className="eyebrow">A LITTLE MORE HUMAN</span><h2>Your home is more<br/>than a place. It is a<br/><em>feeling you return to.</em></h2><Link to="/about" className="text-link light-link">A little about us <ArrowRight size={16}/></Link></div><span className="manifesto-side">THE ART OF MAKING ROOM</span><span className="manifesto-number">S / 01</span></section>

    <section className="craft-section section-pad"><div className="craft-intro"><span className="eyebrow">GOOD THINGS, MADE WELL</span><h2>Thoughtful by<br/><em>nature.</em></h2><p>We believe a considered home is built over time Ã¢â‚¬â€ with honest materials, patient hands and pieces that make you feel something.</p><Link to="/about" className="text-link">What we believe <ArrowRight size={16}/></Link></div><div className="craft-values"><div className="craft-value"><span>01</span><div><h3>Made with meaning</h3><p>Stories of craft, carried forward in every detail.</p></div><ArrowUpRight size={17}/></div><div className="craft-value"><span>02</span><div><h3>Materials that matter</h3><p>Honest textures chosen to age beautifully with you.</p></div><ArrowUpRight size={17}/></div><div className="craft-value"><span>03</span><div><h3>Room to be yourself</h3><p>Good design should feel like you, not anyone else.</p></div><ArrowUpRight size={17}/></div><div className="craft-visual"><img src="https://images.unsplash.com/photo-1616486338812-3dadae4b4ace?auto=format&fit=crop&w=1000&q=85" alt="Handcrafted objects and interior materials" loading="lazy"/><span>MADE SLOWLY. LOVED LONGER.</span></div></div></section>

    <section className="new-arrivals-section section-pad"><div className="arrival-color-panel"><span className="eyebrow">JUST FOUND THEIR WAY HERE</span><h2>New things.<br/><em>New feelings.</em></h2><p>Fresh from our makers and ready to find their place in your story.</p><Link to="/shop?sort=newest" className="button button-light">MEET THE NEW ARRIVALS <ArrowRight size={16}/></Link><span className="arrival-deco">Ã¢Å“Â³</span></div><div className="arrival-products">{arrivals.map((p,i)=><ProductCard key={p.id} product={p} index={i}/>)}</div></section>

    <section className="testimonial-section section-pad"><span className="eyebrow">GOOD THINGS, SAID BY GOOD PEOPLE</span><div className="testimonial-quote"><span className="quote-mark">Ã¢â‚¬Å“</span><blockquote>{quotes[testimonial][0]}</blockquote><div className="quote-person"><span className="quote-avatar">{quotes[testimonial][1].charAt(0)}</span><div><b>{quotes[testimonial][1]}</b><small>{quotes[testimonial][2]} Ã‚Â· Verified customer</small></div></div><div className="quote-controls"><div><span className="quote-active">0{testimonial+1}</span><span> / 0{quotes.length}</span></div><button onClick={()=>setTestimonial((testimonial+quotes.length-1)%quotes.length)} aria-label="Previous testimonial"><ArrowLeft/></button><button onClick={()=>setTestimonial((testimonial+1)%quotes.length)} aria-label="Next testimonial"><ArrowRight/></button></div></div><span className="testimonial-decoration">A GOOD<br/>PLACE TO<br/>LAND.</span><div className="quote-stars">Ã¢Ëœâ€¦Ã¢Ëœâ€¦Ã¢Ëœâ€¦Ã¢Ëœâ€¦Ã¢Ëœâ€¦</div></section>

    <section className="newsletter-section"><div className="newsletter-orb"/><div className="newsletter-copy"><span className="eyebrow">A LITTLE NOTE FROM OUR WORLD</span><h2>Make room<br/>for <em>beauty.</em></h2><p>Interiors, inspiration, the occasional good thing. Straight to you, never too often.</p></div><div className="newsletter-action"><NewsletterForm/><span>By joining, you agree to receive the occasional lovely email from us.</span></div><span className="newsletter-spark">Ã¢Å“Â³</span></section>
  </main>
}

export function Shop() {
  const { products: catalogProducts, categories, collections, loading: catalogLoading, error: catalogError } = useCatalog()
  const [params,setParams] = useSearchParams()
  const [filterOpen,setFilterOpen] = useState(false)
  const flatCategories = flattenCategories(categories)
  const hasCategoryIdParam = params.has('categoryId')
  const hasLegacyCategoryParam = params.has('category')
  const requestedCategoryId = params.get('categoryId')
  const legacyCategoryName = params.get('category')
  const legacyMatches = hasLegacyCategoryParam ? flatCategories.filter(item => item.name === legacyCategoryName) : []
  const legacyCategory = legacyMatches.length === 1 ? legacyMatches[0] : undefined
  const selectedCategory = flatCategories.find(item => String(item.id) === requestedCategoryId) || (!hasCategoryIdParam ? legacyCategory : undefined)
  const selectedCategoryId = selectedCategory?.id
  const hasCategoryFilter = hasCategoryIdParam || hasLegacyCategoryParam
  const categoryResolutionPending = hasCategoryFilter && catalogLoading
  const ambiguousLegacyCategory = !hasCategoryIdParam && hasLegacyCategoryParam && legacyMatches.length > 1
  const categoryResolutionError = !categoryResolutionPending && hasCategoryFilter
    ? catalogError && categories.length === 0
      ? 'Categories could not be loaded. Please try again.'
      : ambiguousLegacyCategory
        ? `Several categories are named “${legacyCategoryName}”. Choose the intended category from the sidebar.`
        : !selectedCategory
          ? hasCategoryIdParam
            ? `Category ID ${requestedCategoryId || '(empty)'} was not found.`
            : `Category “${legacyCategoryName || ''}” was not found.`
          : ''
    : ''
  const category = selectedCategory ? categoryLabel(selectedCategory) : ambiguousLegacyCategory ? legacyCategoryName : hasCategoryFilter ? (categoryResolutionPending ? 'Finding category…' : 'Category not found') : 'All pieces'
  const includeDescendants = Boolean(selectedCategory && selectedCategory.parentCategoryId == null)
  const [sort,setSort] = useState(params.get('sort')||'featured')
  const [availability,setAvailability] = useState(false)
  const [maxPrice,setMaxPrice] = useState(60000)
  const [filtered,setFiltered] = useState([])
  const [filterLoading,setFilterLoading] = useState(false)
  const [filterError,setFilterError] = useState('')
  const [expandedIds,setExpandedIds] = useState(() => new Set())
  const query=params.get('q')||''
  const collectionId=params.get('collection')||''
  useEffect(() => {
    if (hasCategoryIdParam || !hasLegacyCategoryParam || catalogLoading || legacyMatches.length !== 1 || !selectedCategory) return
    const next = new URLSearchParams(params)
    next.delete('category')
    next.set('categoryId', String(selectedCategory.id))
    setParams(next, { replace: true })
  }, [catalogLoading, hasCategoryIdParam, hasLegacyCategoryParam, legacyMatches.length, params, selectedCategoryId, setParams])
  useEffect(() => {
    if (!selectedCategory) return
    const ancestors = new Set()
    let parentId = selectedCategory.parentCategoryId
    while (parentId != null) {
      ancestors.add(String(parentId))
      const parent = flatCategories.find(item => String(item.id) === String(parentId))
      parentId = parent?.parentCategoryId
    }
    if (ancestors.size) setExpandedIds(current => new Set([...current, ...ancestors]))
  }, [selectedCategoryId, categories])
  useEffect(() => {
    let active = true
    if (categoryResolutionPending || categoryResolutionError) {
      setFiltered([])
      setFilterError('')
      setFilterLoading(false)
      return () => { active = false }
    }
    const canUseSharedProducts = selectedCategoryId == null && !query && !availability && sort === 'featured'
    if (canUseSharedProducts && catalogLoading) {
      setFilterLoading(true)
      return () => { active = false }
    }
    if (canUseSharedProducts && !catalogError && catalogProducts.every(product => Number(product.price) <= maxPrice)) {
      const collection = collections.find(item => String(item.id) === collectionId)
      setFiltered(collection ? catalogProducts.filter(item => collection.productIds?.includes(item.id)) : catalogProducts)
      setFilterError('')
      setFilterLoading(false)
      return () => { active = false }
    }
    setFilterLoading(true); setFilterError('')
    getProducts({ categoryId: selectedCategoryId, includeDescendants: selectedCategoryId == null ? undefined : includeDescendants, q: query, maxPrice, inStock: availability ? true : undefined, sort: ({low:'price-low',high:'price-high'})[sort] || sort })
      .then(items => { if (active) { const collection=collections.find(item=>String(item.id)===collectionId);setFiltered(collection?items.filter(item=>collection.productIds?.includes(item.id)):items) } })
      .catch(error => { if (active) { setFiltered([]); setFilterError(error.message || 'Unable to load products from the catalog API.') } })
      .finally(() => { if (active) setFilterLoading(false) })
    return () => { active = false }
  }, [categories, catalogProducts, catalogError, catalogLoading, categoryResolutionError, categoryResolutionPending, collections, collectionId, selectedCategoryId, includeDescendants, query, sort, availability, maxPrice])
  const chooseCategory=id=>{const next=new URLSearchParams(params);next.delete('category');if(id==null)next.delete('categoryId');else next.set('categoryId',String(id));setParams(next)}
  const toggleCategory=id=>setExpandedIds(current=>{const next=new Set(current);next.has(id)?next.delete(id):next.add(id);return next})
  const totalCategoryCount=categories.reduce((sum,item)=>sum+(item.productCount||0),0)
  return <main className="shop-page"><div className="shop-banner"><div className="shop-banner-art"><img src="https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=1800&q=85" alt=""/></div><div className="shop-banner-content"><Breadcrumb items={[{label:'Shop'}]}/><span className="eyebrow">A WELL-CONSIDERED PLACE TO BEGIN</span><h1>Shop the<br/><em>collection.</em></h1><p>Objects for the rooms you love and the life that happens in them.</p><span className="banner-count">{String(categories.reduce((sum,item)=>sum+item.productCount,0)).padStart(2,'0')} PIECES, CHOSEN WITH CARE</span></div><span className="shop-banner-stamp">THE<br/>GOOD<br/>STUFF</span></div>
    <div className="shop-content"><aside className={`filter-sidebar ${filterOpen?'filters-open':''}`}><div className="filter-head"><span className="eyebrow">MAKE IT YOURS</span><button className="filter-close" onClick={()=>setFilterOpen(false)}><X/></button></div><div className="filter-group"><h3>Category</h3><button type="button" className={`filter-option ${selectedCategoryId == null?'selected':''}`} onClick={()=>chooseCategory(null)}><span>All pieces</span><span>{totalCategoryCount}</span></button><CategoryNavigation categories={categories} selectedId={selectedCategoryId} onSelect={chooseCategory} expandedIds={expandedIds} onToggle={toggleCategory}/></div><div className="filter-group price-filter"><h3>Price <small>Up to {money(maxPrice)}</small></h3><input type="range" min="3000" max="60000" step="1000" value={maxPrice} onChange={e=>setMaxPrice(Number(e.target.value))} aria-label="Maximum price"/><div><span>{money(3000)}</span><span>{money(60000)}</span></div></div><div className="filter-group"><label className="availability-toggle"><span><b>In stock</b><small>Ready to find a home</small></span><input type="checkbox" checked={availability} onChange={e=>setAvailability(e.target.checked)}/><i/></label></div><button className="clear-filters" onClick={()=>{chooseCategory(null);setMaxPrice(60000);setAvailability(false);setSort('featured')}}>CLEAR ALL FILTERS</button></aside>
      <section className="shop-products"><div className="shop-toolbar"><div><span className="eyebrow">A GOOD PLACE TO LOOK</span><p>{query?<>Showing results for <b>Ã¢â‚¬Å“{query}Ã¢â‚¬Â</b></>:category}</p></div><div className="toolbar-actions"><span>{filtered.length} pieces</span><button className="mobile-filter-button" onClick={()=>setFilterOpen(true)}><SlidersHorizontal size={16}/> FILTER</button><label className="sort-control"><span>Sort by</span><select value={sort} onChange={e=>setSort(e.target.value)}><option value="featured">Featured</option><option value="newest">Newest</option><option value="low">Price: low to high</option><option value="high">Price: high to low</option><option value="rating">Highest rated</option></select><ChevronDown size={14}/></label></div></div>
        {categoryResolutionPending?<p className="catalog-notice" role="status">Finding the requested categoryÃ¢â‚¬Â¦</p>:categoryResolutionError?<p className="catalog-notice" role="alert">{categoryResolutionError}</p>:(catalogLoading||filterLoading)&&<p className="catalog-notice">Finding the good thingsÃ¢â‚¬Â¦</p>}{!categoryResolutionPending&&!categoryResolutionError&&filterError&&!catalogError&&<p className="catalog-notice" role="alert">{filterError}</p>}{!categoryResolutionPending&&!categoryResolutionError&&filtered.length?<div className="product-grid shop-grid">{filtered.map((p,i)=><ProductCard key={p.id} product={p} index={i}/>)}</div>:(!categoryResolutionPending&&!categoryResolutionError&&!catalogError&&!catalogLoading&&!filterLoading&&!filterError)&&<EmptyState type="search" onAction={()=>{chooseCategory(null);setMaxPrice(60000)}}/>}
      </section></div>{filterOpen&&<div className="filter-scrim" onClick={()=>setFilterOpen(false)}/>}
  </main>
}

export function ProductDetails() {
  const {id}=useParams();const {products:catalogProducts}=useCatalog();const {addToCart,toggleWishlist,wishlist}=useStore();const [qty,setQty]=useState(1);const [active,setActive]=useState(0);const [expanded,setExpanded]=useState('Details');const [full,setFull]=useState(false);const [product,setProduct]=useState(null);const [loading,setLoading]=useState(true);const [error,setError]=useState('');const [reviewData,setReviewData]=useState({reviews:[],count:0,averageRating:0});const [reviewRating,setReviewRating]=useState(5);const [reviewText,setReviewText]=useState('');const [reviewError,setReviewError]=useState('');const [reviewNotice,setReviewNotice]=useState('');const [reviewBusy,setReviewBusy]=useState(false);const navigate=useNavigate()
  useEffect(()=>{let active=true;setLoading(true);setError('');getProduct(id).then(item=>{if(active)setProduct(item)}).catch(err=>{if(active){setProduct(null);setError(err.message||'Unable to load this product.')}}).finally(()=>{if(active)setLoading(false)});return()=>{active=false}},[id])
  useEffect(()=>{let active=true;getProductReviews(id).then(result=>{if(active)setReviewData(result)}).catch(()=>{if(active)setReviewData({reviews:[],count:0,averageRating:0})});return()=>{active=false}},[id])
  if(loading) return <main className="product-detail-page"><p className="catalog-notice">Finding this pieceÃ¢â‚¬Â¦</p></main>
  if(error) return <main className="product-detail-page"><p className="catalog-notice">{error}</p><Link className="button button-dark" to="/shop">BACK TO SHOP <ArrowRight size={16}/></Link></main>
  if(!product) return <NotFound/>
  const submitReview=async event=>{event.preventDefault();setReviewBusy(true);setReviewError('');setReviewNotice('');try{await submitProductReview(id,{rating:Number(reviewRating),text:reviewText});setReviewNotice('Thank you. Your review has been sent for approval.');setReviewText('')}catch(failure){setReviewError(failure.message||'We could not submit your review.')}finally{setReviewBusy(false)}}
  const liked=wishlist.some(p=>p.id===product.id);const recommended=catalogProducts.filter(p=>p.id!==product.id&&p.category===product.category).slice(0,4);const related=recommended.length?recommended:catalogProducts.filter(p=>p.id!==product.id&&p.isFeatured).slice(0,4)
  return <main className="product-detail-page"><div className="detail-topline"><Breadcrumb items={[{label:'Shop',to:'/shop'},{label:product.category,to:`/shop?categoryId=${product.categoryId}`},{label:product.name}]}/><span>REF. {product.id.slice(0,7).toUpperCase()}</span></div><div className="product-detail-layout"><div className="gallery"><div className="gallery-main" onClick={()=>setFull(true)}><img src={product.images[active]} alt={product.name}/><button className="zoom-hint" aria-label="View image fullscreen">EXPLORE THE DETAIL <ArrowUpRight size={14}/></button><span className="gallery-count">0{active+1} / 0{product.images.length}</span></div><div className="gallery-thumbnails">{product.images.map((image,i)=><button key={image} className={active===i?'active':''} onClick={()=>setActive(i)} aria-label={`View image ${i+1}`}><img src={image} alt=""/></button>)}</div></div><div className="product-detail-copy"><span className="eyebrow">{product.category.toUpperCase()} / A PIECE TO KEEP</span><h1>{product.name}</h1><div className="detail-rating"><span>Ã¢Ëœâ€¦Ã¢Ëœâ€¦Ã¢Ëœâ€¦Ã¢Ëœâ€¦Ã¢Ëœâ€¦</span><b>{Number(reviewData.averageRating||product.rating).toFixed(1)}</b><a href="#reviews">Read the lovely things ({reviewData.count})</a></div><div className="detail-price">{money(product.price)}</div><div className="detail-rule"/><p className="detail-description">{product.description}</p><p className="detail-availability"><i/> {product.stock>0?`${product.stock} pieces, ready to ship`:'Currently out of stock'}</p><div className="detail-quantity-row"><span>QUANTITY</span><div className="quantity-control"><button onClick={()=>setQty(Math.max(1,qty-1))} aria-label="Decrease quantity"><Minus/></button><span>{qty}</span><button onClick={()=>setQty(Math.min(product.stock,qty+1))} disabled={qty>=product.stock} aria-label="Increase quantity"><Plus/></button></div></div><button className="button button-dark button-full add-detail" disabled={product.stock<=0||qty>product.stock} onClick={()=>{if(addToCart(product,qty))setQty(1)}}>ADD TO BAG <span>{money(product.price*qty)}</span><ArrowRight size={17}/></button><button className={`detail-wishlist ${liked?'liked':''}`} onClick={()=>toggleWishlist(product)}><Heart size={17} fill={liked?'currentColor':'none'}/>{liked?'SAVED TO YOUR WISHLIST':'SAVE TO WISHLIST'}</button><div className="detail-perks"><div><span>Ã¢Å“Â³</span><p>Complimentary delivery<br/>on orders over Ã¢â€šÂ¹5,000</p></div><div><span>Ã¢â€ Âº</span><p>Thoughtful returns<br/>within 14 days</p></div></div><div className="detail-accordions">{[['Details',product.description],['Materials & dimensions',`${product.material}. ${product.dimensions}.`],['Care instructions',product.careInstructions],['Shipping & delivery','Carefully packed and delivered to your door. Complimentary delivery on orders over Ã¢â€šÂ¹5,000.']].map(([label,body])=><div className="detail-accordion" key={label}><button onClick={()=>setExpanded(expanded===label?'':label)}><span>{label}</span><span className={`accordion-plus ${expanded===label?'open':''}`}>+</span></button>{expanded===label&&<p>{body}</p>}</div>)}</div></div></div>
    <section className="product-reviews section-pad" id="reviews"><div className="review-section-heading"><div><span className="eyebrow">THOUGHTS FROM OUR CUSTOMERS</span><h2>Words from <em>home.</em></h2></div><span>{reviewData.count} approved {reviewData.count===1?'review':'reviews'} · {Number(reviewData.averageRating||0).toFixed(1)} / 5</span></div><div className="review-layout"><div className="review-list">{reviewData.reviews?.length?reviewData.reviews.map(review=><article className="public-review" key={review.id}><div><strong>{review.customerName}</strong><span>{'★'.repeat(review.rating)}{'☆'.repeat(5-review.rating)}</span></div><p>{review.text}</p><time>{new Date(review.createdAt).toLocaleDateString('en-IN',{day:'2-digit',month:'short',year:'numeric'})}</time></article>):<p className="review-empty">No approved reviews yet. A little note from you could be the first.</p>}</div><aside className="review-form-card"><span className="eyebrow">A NOTE FROM YOU</span><h3>Have you brought it home?</h3>{isAuthenticated()&&!isAdmin()?<form onSubmit={submitReview}><label>Rating<select value={reviewRating} onChange={event=>setReviewRating(event.target.value)}>{[5,4,3,2,1].map(value=><option value={value} key={value}>{value} / 5</option>)}</select></label><label>Your review<textarea required minLength="5" maxLength="2000" value={reviewText} onChange={event=>setReviewText(event.target.value)} placeholder="Tell us what you think about this piece."/></label>{reviewError&&<p className="review-form-error" role="alert">{reviewError}</p>}{reviewNotice&&<p className="review-form-success" role="status">{reviewNotice}</p>}<button className="button button-dark button-full" disabled={reviewBusy||!reviewText.trim()}>{reviewBusy?'SENDING…':'SUBMIT FOR APPROVAL'} <ArrowRight size={15}/></button><small>Reviews are accepted from customers who purchased this product and are published after moderation.</small></form>:<p><Link to="/login">Sign in</Link> to leave a review after purchasing this piece.</p>}</aside></div></section>
    <section className="complete-look section-pad"><SectionHeading eyebrow="SOME GOOD COMPANY" title="Complete the " italic="feeling." link="Explore all pieces"/><div className="product-grid">{related.map((p,i)=><ProductCard key={p.id} product={p} index={i}/>)}</div></section>
    {full&&<div className="fullscreen-viewer" onClick={()=>setFull(false)}><button className="close-button" onClick={()=>setFull(false)} aria-label="Close image"><X/></button><button className="viewer-prev" onClick={e=>{e.stopPropagation();setActive((active+product.images.length-1)%product.images.length)}} aria-label="Previous image"><ArrowLeft/></button><img src={product.images[active]} alt={product.name}/><button className="viewer-next" onClick={e=>{e.stopPropagation();setActive((active+1)%product.images.length)}} aria-label="Next image"><ArrowRight/></button></div>}
  </main>
}

export function Collections() {
  const { collections, loading } = useCatalog()
  return <main className="collections-page"><div className="collections-intro"><Breadcrumb items={[{label:'Collections'}]}/><span className="eyebrow">A FEW WORLDS, ALL YOURS</span><h1>Curated<br/><em>Collections.</em></h1><p>Different ways to live beautifully. Take your time, see what speaks.</p><span className="collections-count">{String(collections.length).padStart(2,'0')} CURATED WORLDS <i>Ã¢Å“Â³</i></span></div>{loading?<p className="catalog-notice">Finding your collectionsÃ¢â‚¬Â¦</p>:<div className="collections-list">{collections.map(c=><Link to={`/shop?collection=${c.id}`} className={`collection-row collection-row-${c.displayOrder-1}`} key={c.id}><div className="collection-row-image"><img src={c.imageUrl} alt={`${c.name} interiors`} loading="lazy"/><span className="collection-row-number">{String(c.displayOrder).padStart(2,'0')}</span></div><div className="collection-row-copy"><span className="eyebrow">THE SHRINGARA EDIT / {String(c.displayOrder).padStart(2,'0')}</span><h2>{c.name}</h2><p>{c.description}</p><span className="collection-explore">EXPLORE {c.productIds?.length?`${c.productIds.length} PIECES`:'THE COLLECTION'} <ArrowRight size={15}/></span></div></Link>)}</div>}<section className="collection-note"><span className="eyebrow">NOT SURE WHERE TO BEGIN?</span><h2>Start with what<br/>makes you <em>feel.</em></h2><Link className="button button-dark" to="/shop">SHOP ALL PIECES <ArrowRight size={16}/></Link></section></main>
}

export function About() {
  return <main className="about-page"><section className="about-hero"><div className="about-hero-copy"><Breadcrumb items={[{label:'Our story'}]}/><span className="eyebrow">A HOME, LIKE A LIFE, IS NEVER FINISHED</span><h1>Spaces<br/>with <em>soul.</em></h1><p>We believe the things around us should mean something. That a home becomes a home through the pieces we choose, the stories we keep, and the people who make it.</p><a className="circle-link" href="#our-belief"><span>OUR BELIEF</span><ArrowDown size={16}/></a></div><div className="about-hero-image"><img src="https://images.unsplash.com/photo-1616486338812-3dadae4b4ace?auto=format&fit=crop&w=1300&q=90" alt="An intimate and artful living space"/><span>ROOM TO BE YOURSELF / SHRINGARA 2026</span></div><span className="about-sun">Ã¢Å“Â³</span></section><section className="about-belief section-pad" id="our-belief"><div><span className="eyebrow">WHY WE MAKE ROOM</span><h2>Your home is more than a place.<br/>It is a reflection <em>of you.</em></h2></div><p>Ã¢â‚¬ËœShringaraÃ¢â‚¬â„¢ is a feeling of adornment Ã¢â‚¬â€ the thoughtful act of making something beautiful, and making it your own. We bring together contemporary design and Indian-inspired craft to create pieces that belong in real homes, for real living.</p></section><section className="about-mosaic"><div className="mosaic-image mosaic-one"><img src="https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=1000&q=85" alt="Artfully layered home" loading="lazy"/><span>MADE WITH INTENTION</span></div><div className="mosaic-quote"><span className="eyebrow">OUR NORTH STAR</span><h2>Not perfect.<br/>Just <em>perfectly you.</em></h2><p>Good rooms don't happen all at once. They come together, piece by piece.</p></div><div className="mosaic-image mosaic-two"><img src="https://images.unsplash.com/photo-1616486338812-3dadae4b4ace?auto=format&fit=crop&w=1000&q=85" alt="A warm, considered interior" loading="lazy"/><span>MADE TO BE LIVED IN</span></div></section><section className="why-section section-pad"><SectionHeading eyebrow="WHAT WE HOLD CLOSE" title="Good design, " italic="good feeling." copy="A few things we come back to, every time." center/><div className="why-grid">{[['01','Thoughtful design','Form and function, with a little room for surprise.'],['02','Exceptional craft','Made with people who care about how things are made.'],['03','Materials that last','Honest textures and finishes that only get better with time.'],['04','Designed for living','Beautiful, yes. But always meant to be used, loved and lived in.']].map(([n,h,p])=><article className="why-card" key={n}><span>{n}</span><div className="why-spark">Ã¢Å“Â³</div><h3>{h}</h3><p>{p}</p><ArrowUpRight size={16}/></article>)}</div></section><section className="about-end"><span className="eyebrow">THANK YOU FOR BEING HERE</span><h2>Make yourself<br/><em>at home.</em></h2><Link to="/shop" className="button button-light">FIND YOUR SOMETHING <ArrowRight size={16}/></Link></section></main>
}

export function CartPage() {
  const {cart,totalItems,subtotal,shipping,total,increaseQuantity,decreaseQuantity,removeFromCart,toggleWishlist}=useStore();const {products:catalogProducts}=useCatalog();const navigate=useNavigate();const recs=catalogProducts.filter(p=>!cart.some(c=>c.id===p.id)&&p.isFeatured).slice(0,4)
  return <main className="cart-page section-pad"><Breadcrumb items={[{label:'Your bag'}]}/><div className="page-title-row"><div><span className="eyebrow">GOOD THINGS, GATHERED</span><h1>Your bag <em>({totalItems})</em></h1></div><Link to="/shop" className="text-link">Keep exploring <ArrowRight size={16}/></Link></div>{cart.length?<><div className="cart-page-layout"><section className="cart-table"><div className="cart-table-head"><span>YOUR PIECES</span><span>QUANTITY</span><span>SUBTOTAL</span></div>{cart.map(item=><div className="cart-page-line" key={item.id}><Link to={`/product/${item.id}`} className="cart-page-image"><img src={item.images[0]} alt=""/></Link><div className="cart-page-item"><span>{item.category}</span><Link to={`/product/${item.id}`}>{item.name}</Link><b>{money(item.price)}</b><div className="cart-mobile-controls"><div className="quantity-control"><button onClick={()=>decreaseQuantity(item.id)} aria-label="Decrease"><Minus/></button><span>{item.quantity}</span><button onClick={()=>increaseQuantity(item.id)} aria-label="Increase"><Plus/></button></div><button className="remove-line" onClick={()=>removeFromCart(item.id)}>Remove</button><button className="remove-line save-for-later" onClick={()=>{toggleWishlist(item);removeFromCart(item.id)}}>Save for later</button></div></div><div className="cart-desktop-quantity"><div className="quantity-control"><button onClick={()=>decreaseQuantity(item.id)} aria-label="Decrease"><Minus/></button><span>{item.quantity}</span><button onClick={()=>increaseQuantity(item.id)} aria-label="Increase"><Plus/></button></div><button className="remove-line" onClick={()=>removeFromCart(item.id)}>Remove</button><button className="remove-line save-for-later" onClick={()=>{toggleWishlist(item);removeFromCart(item.id)}}>Save for later</button></div><b className="cart-line-subtotal">{money(item.price*item.quantity)}</b></div>)}</section><aside className="order-summary"><span className="eyebrow">THE LITTLE DETAILS</span><h2>Order summary</h2><div className="summary-row"><span>Subtotal Ã‚Â· {totalItems} pieces</span><span>{money(subtotal)}</span></div><div className="summary-row"><span>Delivery</span><span>{shipping?'Ã¢â€šÂ¹350':'Complimentary'}</span></div><p className="summary-caption">{shipping?'Complimentary delivery on orders over Ã¢â€šÂ¹5,000.':'Your delivery is on us.'}</p><div className="summary-row summary-total"><span>Total</span><span>{money(total)}</span></div><small>Taxes included where applicable.</small><button className="button button-dark button-full" onClick={()=>navigate(isAuthenticated()?'/checkout':'/login')}>CONTINUE TO CHECKOUT <ArrowRight size={16}/></button><div className="checkout-trust"><span>Ã¢â„¢Â§</span> Secure Razorpay test checkout.</div></aside></div><div className="recommendation-block"><SectionHeading eyebrow="A LITTLE MORE TO LOVE" title="You may also " italic="love."/><div className="product-grid">{recs.map((p,i)=><ProductCard key={p.id} product={p} index={i}/>)}</div></div></>:<div className="cart-empty-wrap"><EmptyState type="cart" onAction={()=>navigate('/shop')}/><div className="recommendation-block"><SectionHeading eyebrow="A FEW GOOD PLACES TO BEGIN" title="Meet the " italic="favourites."/><div className="product-grid">{recs.map((p,i)=><ProductCard key={p.id} product={p} index={i}/>)}</div></div></div>}</main>
}

export function WishlistPage() {
  const {wishlist,removeFromWishlist,addToCart}=useStore();const navigate=useNavigate()
  return <main className="wishlist-page section-pad"><Breadcrumb items={[{label:'Wishlist'}]}/><div className="page-title-row"><div><span className="eyebrow">THE PIECES YOU'RE THINKING ABOUT</span><h1>Your <em>wishlist.</em></h1></div><span className="wishlist-total">{wishlist.length} {wishlist.length===1?'piece':'pieces'} saved</span></div>{wishlist.length?<div className="wishlist-grid">{wishlist.map((p,i)=><article className="wishlist-card" key={p.id}><Link to={`/product/${p.id}`} className="wishlist-image"><img src={p.images[0]} alt={p.name}/><span className="wishlist-number">0{i+1}</span></Link><button className="wishlist-remove" onClick={()=>removeFromWishlist(p.id)} aria-label={`Remove ${p.name}`}><X size={16}/></button><div className="wishlist-card-info"><div><span className="product-category">{p.category}</span><Link to={`/product/${p.id}`}>{p.name}</Link><b>{money(p.price)}</b></div><button className="button button-outline" onClick={()=>{if(addToCart(p))removeFromWishlist(p.id)}}>MOVE TO BAG <ArrowRight size={15}/></button></div></article>)}</div>:<EmptyState type="wishlist" onAction={()=>navigate('/shop')}/>}</main>
}

export function AuthPage({register=false}) {
  const [error,setError]=useState('');const [busy,setBusy]=useState(false);const navigate=useNavigate();const location=useLocation()
  if (isAuthenticated()) {
    const requestedPath = location.state?.from?.pathname
    const destination = requestedPath === '/checkout' || requestedPath === '/orders' || requestedPath?.startsWith('/orders/') ? requestedPath : '/'
    return <Navigate to={isAdmin()?'/admin':destination} replace />
  }
  const submitAuth=async e=>{e.preventDefault();setError('');setBusy(true);const fields=new FormData(e.currentTarget);const email=fields.get('email');const password=fields.get('password');try{if(register){if(password!==fields.get('confirmPassword'))throw new Error('Your passwords do not match.');await registerAccount({fullName:fields.get('fullName'),email,password});sessionStorage.setItem('authEmail',email);sessionStorage.setItem('authPurpose','email');navigate('/verify-email');return}const session=await loginAccount({email,password});if(session?.account?.role==='ADMIN'){logout();setError('Administrator accounts must use the Admin Login.');return}const requestedPath=location.state?.from?.pathname;const destination=requestedPath==='/checkout'||requestedPath==='/orders'||requestedPath?.startsWith('/orders/')?requestedPath:'/';navigate(destination,{replace:true})}catch(err){const registrationDenied=register&&(err.status===401||err.status===403);setError(err instanceof TypeError?'Unable to reach the server. Check that the backend is running, then try again.':registrationDenied?`The server rejected public registration (HTTP ${err.status}): ${err.message}`:err.status===401?'Invalid email or password.':err.status===409?'An account already exists with that email or username.':err.message||'We could not complete that request. Please try again.')}finally{setBusy(false)}}
  return <main className="auth-page"><div className="auth-visual"><img src="https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=1400&q=90" alt="A welcoming living space"/><div className="auth-visual-shade"/><Link className="auth-brand" to="/">SHRINGARA<small>INTERIORS</small></Link><div className="auth-quote"><span className="eyebrow">A GOOD PLACE TO COME BACK TO</span><p>Ã¢â‚¬Å“The best rooms<br/>feel a little like <em>you.</em>Ã¢â‚¬Â</p><span>Ã¢â‚¬â€ THE SHRINGARA WAY</span></div><span className="auth-visual-number">S / 01</span></div><div className="auth-form-wrap"><Breadcrumb items={[{label:register?'Create account':'Welcome back'}]}/><div className="auth-form-content"><span className="eyebrow">{register?'LETÃ¢â‚¬â„¢S MAKE THIS YOURS':'GOOD TO SEE YOU AGAIN'}</span><h1>{register?'A lovely place to begin.':'Welcome back to Shringara.'}</h1><p>{register?'Create an account to keep your favourites close.':'Sign in to see what you have saved and find your next good thing.'}</p>{!register&&location.state?.registrationSuccess&&<p className="auth-success-note" role="status">Account created successfully. Please login to continue.</p>}{error&&<p className="auth-error" role="alert">{error}</p>}<form className="auth-form" onSubmit={submitAuth}>{register&&<label>Full name<input name="fullName" type="text" placeholder="Your name" required autoComplete="name"/></label>}<label>Email address<input name="email" type="email" placeholder="you@example.com" required autoComplete="email"/></label><label>Password<input name="password" type="password" placeholder="At least 10 characters" minLength="10" required autoComplete={register?'new-password':'current-password'}/></label>{register&&<label>Confirm password<input name="confirmPassword" type="password" placeholder="Once more, for good measure" minLength="10" required autoComplete="new-password"/></label>}{!register&&<div className="remember-row"><label className="remember-label"><input type="checkbox"/> Remember me</label><Link to="/forgot-password">Forgot password?</Link></div>}<button className="button button-dark button-full" disabled={busy}>{busy?'PLEASE WAITÃ¢â‚¬Â¦':register?'CREATE MY ACCOUNT':'SIGN IN'} <ArrowRight size={16}/></button><span className="auth-legal">By continuing, you agree to our <a href="#terms">Terms</a> and <a href="#privacy">Privacy Policy</a>.</span></form><div className="auth-switch">{register?'Already have an account?':'New around here?'} <Link to={register?'/login':'/register'}>{register?'Sign in':'Create an account'} <ArrowRight size={14}/></Link></div></div></div></main>
}

export function NotFound() {return <main className="not-found"><span className="not-found-number">404</span><span className="eyebrow">THIS CORNER DOESN'T EXIST (YET)</span><h1>Looks like we took<br/>a <em>wrong turn.</em></h1><p>The page you're looking for may have moved. Let's get you back to the good things.</p><Link to="/" className="button button-dark">TAKE ME HOME <ArrowRight size={16}/></Link><span className="not-found-spark">Ã¢Å“Â³</span></main>}
