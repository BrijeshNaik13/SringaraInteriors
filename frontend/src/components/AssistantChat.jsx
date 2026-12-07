import { useEffect, useRef, useState } from 'react'
import { MessageCircle, Send, X } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useCatalog } from '../context/CatalogContext.jsx'
import { request } from '../services/api.js'
import { money } from '../utils/format.js'

const greeting = { role: 'assistant', content: 'Hello. I can help you find pieces from our collection or suggest ideas for your space.' }

const cleanMarkdown = value => value.replace(/\*\*(.*?)\*\*/g, '$1').replace(/__(.*?)__/g, '$1').replace(/\*(.*?)\*/g, '$1').replace(/_(.*?)_/g, '$1').trim()
const splitMarkdownRow = line => {
  const value = line.trim().replace(/^\|/, '').replace(/\|$/, '')
  return value.split(/(?<!\\)\|/).map(cell => cleanMarkdown(cell.replace(/\\\|/g, '|').trim()))
}
const isMarkdownSeparator = line => {
  const cells = splitMarkdownRow(line)
  return cells.length > 1 && cells.every(cell => /^:?-{3,}:?$/.test(cell.replace(/\s/g, '')))
}

function renderInline(text, products) {
  const parts = []
  const pattern = /\[([^\]]+)\]\((\/product\/[^)]+)\)|(\/product\/\d+)/g
  let cursor = 0
  let match
  while ((match = pattern.exec(text))) {
    if (match.index > cursor) parts.push(cleanMarkdown(text.slice(cursor, match.index)))
    const path = match[2] || match[3]
    const id = path.match(/\/product\/([^/?#]+)/)?.[1]
    const product = products.find(item => String(item.id) === id)
    const label = match[1] || product?.name || 'View product'
    parts.push(<Link key={`${match.index}-${id}`} to={`/product/${product?.id || id}`}>{label}</Link>)
    cursor = pattern.lastIndex
  }
  if (cursor < text.length) parts.push(cleanMarkdown(text.slice(cursor)))
  return parts
}

function ProductRecommendations({ content, products }) {
  const lines = content.split(/\r?\n/)
  const records = []
  const removed = new Set()
  for (let i = 0; i < lines.length; i += 1) {
    if (!lines[i].includes('|')) continue
    const headers = splitMarkdownRow(lines[i])
    if (!headers.some(header => /product|name/i.test(header)) || !isMarkdownSeparator(lines[i + 1] || '')) continue
    const headerIndex = label => headers.findIndex(header => header.toLowerCase().includes(label))
    const nameIndex = headerIndex('product') >= 0 ? headerIndex('product') : headerIndex('name')
    const priceIndex = headerIndex('price')
    if (nameIndex < 0) continue
    removed.add(i); removed.add(i + 1)
    let row = i + 2
    while (row < lines.length && lines[row].includes('|')) {
      const cells = splitMarkdownRow(lines[row])
      const rawName = cells[nameIndex] || ''
      const idFromLink = lines[row].match(/\/product\/([^/?#)\s]+)/)?.[1]
      const exact = products.find(product => idFromLink && String(product.id) === idFromLink)
      const name = rawName.replace(/\[([^\]]+)\]\([^)]*\)/g, '$1').replace(/[*_`]/g, '').trim()
      const normalized = name.toLowerCase().replace(/[^a-z0-9]+/g, '')
      const match = exact || products.find(product => {
        const candidate = String(product.name || '').toLowerCase().replace(/[^a-z0-9]+/g, '')
        return candidate && candidate === normalized
      })
      const priceText = cells[priceIndex] || ''
      const amount = priceText.match(/[\d,]+(?:\.\d+)?/)?.[0]?.replace(/,/g, '')
      const fields = headers.map((header, index) => ({ header, value: cells[index] })).filter(field => field.value && !/product|name|price/i.test(field.header))
      if (name) records.push({ name: match?.name || name, product: match, productId: match?.id || idFromLink, price: match?.price ?? (amount ? Number(amount) : null), fields })
      removed.add(row); row += 1
    }
    i = row - 1
  }
  const remainder = lines.filter((_, index) => !removed.has(index)).join('\n').trim()
  return <>
    {remainder && <p className="assistant-reply-text">{remainder.split(/\r?\n/).map((line, index) => <span key={index}>{index > 0 && <br/>}{renderInline(line, products)}</span>)}</p>}
    {records.length > 0 && <div className="assistant-product-grid">{records.map((item, index) => <article className="assistant-product-card" key={`${item.productId || item.name}-${index}`}>
      <span className="assistant-product-category">{item.product?.category || item.fields.find(field => /category/i.test(field.header))?.value || 'A Shringara pick'}</span>
      <strong>{item.name}</strong>
      {item.price != null && <b className="assistant-product-price">{money(item.price)}</b>}
      {item.fields.filter(field => /material|dimension/i.test(field.header)).slice(0, 2).map(field => <small key={field.header}><span>{field.header}:</span> {field.value}</small>)}
      {item.productId && <Link className="assistant-product-link" to={`/product/${item.productId}`}>View details <span aria-hidden="true">→</span></Link>}
    </article>)}</div>}
  </>
}

export default function AssistantChat() {
  const catalog = useCatalog()
  const products = catalog?.products || []
  const [open, setOpen] = useState(false)
  const [messages, setMessages] = useState([greeting])
  const [draft, setDraft] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const endRef = useRef(null)
  const sendingRef = useRef(false)
  useEffect(() => {
    const end = endRef.current
    if (typeof end?.scrollIntoView === 'function') {
      end.scrollIntoView({ block: 'nearest', behavior: 'smooth' })
    }
  }, [messages, open])

  const send = async event => {
    event.preventDefault()
    const message = draft.trim()
    if (!message || sendingRef.current) return
    const prior = messages.slice(1).slice(-6)
    setMessages(current => [...current, { role: 'user', content: message }])
    setDraft(''); setBusy(true); setError(''); sendingRef.current = true
    try {
      const result = await request('/assistant/chat', { method: 'POST', body: { message, history: prior } })
      const reply = typeof result?.reply === 'string' ? result.reply.trim() : ''
      if (!reply) throw new Error('The assistant returned an empty reply. Please try again.')
      setMessages(current => [...current, { role: 'assistant', content: reply }])
    } catch (failure) {
      setError(failure.message || 'The assistant could not reply. Please try again.')
    } finally { sendingRef.current = false; setBusy(false) }
  }

  return <div className="assistant-chat">
    {open && <section className="assistant-panel" aria-label="Shringara shopping assistant">
      <header className="assistant-header"><div><span className="eyebrow">SHRINGARA INTERIORS</span><strong>Your decor assistant</strong></div><button type="button" onClick={() => setOpen(false)} aria-label="Close assistant"><X size={18}/></button></header>
      <div className="assistant-messages" aria-live="polite">{messages.map((item, index) => <div key={`${index}-${item.role}`} className={`assistant-message ${item.role}`}>{item.role === 'assistant' ? <ProductRecommendations content={item.content} products={products}/> : item.content}</div>)}{busy && <div className="assistant-message assistant">Thinking…</div>}{error && <p className="assistant-error" role="alert">{error}</p>}<div ref={endRef}/></div>
      <form className="assistant-compose" onSubmit={send}><label className="sr-only" htmlFor="assistant-message">Message the decor assistant</label><input id="assistant-message" value={draft} onChange={event => setDraft(event.target.value)} placeholder="Ask about a product or room…" maxLength={1200} disabled={busy}/><button aria-label="Send message" type="submit" disabled={busy || !draft.trim()}><Send size={17}/></button></form>
    </section>}
    <button className="assistant-launcher" type="button" onClick={() => setOpen(value => !value)} aria-label={open ? 'Close decor assistant' : 'Open decor assistant'}>{open ? <X size={22}/> : <><MessageCircle size={20}/><span>Ask our AI</span></>}</button>
  </div>
}
