import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { Bell, Check, CheckCheck, Trash2 } from 'lucide-react'
import { Breadcrumb } from '../components/Storefront.jsx'
import { deleteNotification, getNotifications, markAllNotificationsRead, markNotificationRead } from '../services/storeFeatureService.js'
import './notifications.css'

export default function NotificationsPage(){
  const [items,setItems]=useState([]),[loading,setLoading]=useState(true),[error,setError]=useState('')
  const load=useCallback(async()=>{try{setError('');setItems(await getNotifications())}catch(failure){setError(failure.message||'Unable to load notifications.')}finally{setLoading(false)}},[])
  useEffect(()=>{load();const timer=setInterval(load,30000);return()=>clearInterval(timer)},[load])
  const markRead=async id=>{try{await markNotificationRead(id);setItems(current=>current.map(item=>item.id===id?{...item,read:true}:item))}catch(e){setError(e.message)}}
  const markAll=async()=>{try{await markAllNotificationsRead();setItems(current=>current.map(item=>({...item,read:true})))}catch(e){setError(e.message)}}
  const remove=async id=>{try{await deleteNotification(id);setItems(current=>current.filter(item=>item.id!==id))}catch(e){setError(e.message)}}
  return <main className="notifications-page section-pad"><Breadcrumb items={[{label:'Notifications'}]}/><header className="notifications-heading"><span className="eyebrow">A LITTLE NOTE FROM YOUR SHRINGARA WORLD</span><h1>Your <em>notifications.</em></h1><p>Order and payment updates, gathered in one place.</p>{items.some(item=>!item.read)&&<button className="button button-outline" onClick={markAll}><CheckCheck size={15}/> MARK ALL AS READ</button>}</header>
    {error&&<p className="notifications-error" role="alert">{error}</p>}{loading?<p className="catalog-notice">Gathering your updates…</p>:items.length===0?<div className="notifications-empty"><Bell size={24}/><h2>All caught up.</h2><p>Your order updates and store notes will appear here.</p></div>:<div className="notification-list">{items.map(item=><article className={`notification-card ${item.read?'':'unread'}`} key={item.id}><span className="notification-mark"><Bell size={16}/></span><div className="notification-copy"><span className="eyebrow">{item.type.replaceAll('_',' ')}</span><h2>{item.title}</h2><p>{item.message}</p><time>{new Date(item.createdAt).toLocaleString('en-IN',{dateStyle:'medium',timeStyle:'short'})}</time>{item.orderId&&<Link to={`/orders/${item.orderId}`} className="notification-order-link">View order SI{item.orderId} →</Link>}</div><div className="notification-actions">{!item.read&&<button onClick={()=>markRead(item.id)} aria-label="Mark as read" title="Mark as read"><Check size={15}/></button>}<button onClick={()=>remove(item.id)} aria-label="Dismiss notification" title="Dismiss"><Trash2 size={15}/></button></div></article>)}</div>}
  </main>
}
