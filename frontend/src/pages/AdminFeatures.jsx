import { useCallback, useEffect, useState } from 'react'
import { Check, Pencil, Plus, Trash2, X } from 'lucide-react'
import * as admin from '../services/adminService.js'

const blank = {
  Collections: { name:'',description:'',imageUrl:'',displayOrder:1,active:true,productIds:'' },
  Banners: { title:'',subtitle:'',imageUrl:'',buttonText:'Shop now',destinationUrl:'/shop',displayOrder:1,startsAt:'',endsAt:'',active:true },
  Coupons: { code:'',description:'',discountType:'PERCENTAGE',discountValue:'',minimumOrderAmount:0,maximumDiscountAmount:'',startsOn:'',expiresOn:'',usageLimit:'',perCustomerLimit:1,active:true },
}
const config = {
  Collections:{load:admin.getAdminCollections,create:admin.createAdminCollection,update:admin.updateAdminCollection,remove:admin.deleteAdminCollection,fields:[['name','Name'],['description','Description','textarea'],['imageUrl','Image URL'],['displayOrder','Display order','number'],['productIds','Product IDs (comma separated)']]},
  Banners:{load:admin.getAdminBanners,create:admin.createAdminBanner,update:admin.updateAdminBanner,remove:admin.deleteAdminBanner,fields:[['title','Title'],['subtitle','Subtitle'],['imageUrl','Image URL'],['buttonText','Button text'],['destinationUrl','Destination URL'],['displayOrder','Display order','number'],['startsAt','Starts at','datetime-local'],['endsAt','Ends at','datetime-local']]},
  Coupons:{load:admin.getAdminCoupons,create:admin.createAdminCoupon,update:admin.updateAdminCoupon,remove:admin.deleteAdminCoupon,fields:[['code','Code'],['description','Description'],['discountType','Discount type','select',['PERCENTAGE','FIXED']],['discountValue','Discount value','number'],['minimumOrderAmount','Minimum order (INR)','number'],['maximumDiscountAmount','Maximum discount (INR)','number'],['startsOn','Starts on','date'],['expiresOn','Expires on','date'],['usageLimit','Usage limit','number'],['perCustomerLimit','Per customer limit','number']]},
}
const human=value=>String(value??'').replaceAll('_',' ')

export default function AdminFeatures({section}) {
  const [rows,setRows]=useState([]),[form,setForm]=useState(null),[editing,setEditing]=useState(null),[query,setQuery]=useState(''),[status,setStatus]=useState(''),[busy,setBusy]=useState(false),[error,setError]=useState(''),[notice,setNotice]=useState(''),[couponUsage,setCouponUsage]=useState(null)
  const load=useCallback(async()=>{setBusy(true);setError('');try{
    let result
    if(config[section]) result=await config[section].load({q:query,active:status===''?undefined:status==='true'})
    else if(section==='Reviews') result=await admin.getAdminReviews({q:query,status:status||undefined})
    else result=await admin.getAdminNotifications()
    setRows(Array.isArray(result)?result:[])
  }catch(e){setError(e.message||'Could not load data.')}finally{setBusy(false)}},[section,query,status])
  useEffect(()=>{load()},[load])
  const beginEdit=row=>{
    const initial={...blank[section],...row}
    if(section==='Collections') initial.productIds=(row.productIds||[]).join(', ')
    if(section==='Banners') for(const key of ['startsAt','endsAt']) initial[key]=row[key]?new Date(row[key]).toISOString().slice(0,16):''
    setEditing(row);setForm(initial)
  }
  const save=async event=>{event.preventDefault();setError('');try{
    let body={...form}
    if(section==='Collections') body={name:form.name,description:form.description,imageUrl:form.imageUrl,displayOrder:Number(form.displayOrder),active:form.active,productIds:form.productIds?form.productIds.split(',').map(x=>Number(x.trim())).filter(Number.isFinite):[]}
    if(section==='Banners') body={title:form.title,subtitle:form.subtitle,imageUrl:form.imageUrl,buttonText:form.buttonText,destinationUrl:form.destinationUrl,displayOrder:Number(form.displayOrder),startsAt:form.startsAt?new Date(form.startsAt).toISOString():null,endsAt:form.endsAt?new Date(form.endsAt).toISOString():null,active:form.active}
    if(section==='Coupons') body={code:form.code,description:form.description,discountType:form.discountType,discountValue:Number(form.discountValue),minimumOrderAmount:Number(form.minimumOrderAmount||0),maximumDiscountAmount:form.maximumDiscountAmount===''?null:Number(form.maximumDiscountAmount),startsOn:form.startsOn,expiresOn:form.expiresOn,usageLimit:form.usageLimit===''?null:Number(form.usageLimit),perCustomerLimit:Number(form.perCustomerLimit),active:form.active}
    if(editing) await config[section].update(editing.id,body);else await config[section].create(body)
    setForm(null);setEditing(null);setNotice(`${section.slice(0,-1)} saved.`);await load()
  }catch(e){setError(e.message||'Save failed.')}}
  const remove=async row=>{if(!window.confirm(`Delete this ${section.toLowerCase().slice(0,-1)}?`))return;try{await config[section].remove(row.id);await load()}catch(e){setError(e.message)}}
  const toggle=async row=>{try{await (section==='Collections'?admin.updateAdminCollectionStatus:admin.updateAdminBannerStatus)(row.id,!row.active);await load()}catch(e){setError(e.message)}}
  const moderate=async(row,next)=>{try{await admin.updateAdminReviewStatus(row.id,next);await load()}catch(e){setError(e.message)}}
  const showUsage=async row=>{try{setCouponUsage({code:row.code,rows:await admin.getAdminCouponUsage(row.id)})}catch(e){setError(e.message)}}
  const [announcement,setAnnouncement]=useState({title:'',message:''})
  const sendAnnouncement=async e=>{e.preventDefault();try{const result=await admin.announceToCustomers(announcement);setNotice(`Announcement sent to ${result.recipients} customers.`);setAnnouncement({title:'',message:''});await load()}catch(e){setError(e.message)}}

  return <section className="admin-feature-workspace">
    <div className="admin-toolbar admin-feature-toolbar">
      {section!=='Notifications'&&<label className="admin-search"><input placeholder={`Search ${section.toLowerCase()}`} value={query} onChange={e=>setQuery(e.target.value)}/></label>}
      {['Collections','Banners'].includes(section)&&<select aria-label="Filter active status" value={status} onChange={e=>setStatus(e.target.value)}><option value="">All statuses</option><option value="true">Active</option><option value="false">Inactive</option></select>}
      {section==='Reviews'&&<select aria-label="Filter review status" value={status} onChange={e=>setStatus(e.target.value)}><option value="">All reviews</option><option>PENDING</option><option>APPROVED</option><option>REJECTED</option></select>}
      {config[section]&&<button className="admin-add" onClick={()=>{setEditing(null);setForm({...blank[section]})}}><Plus size={14}/> Add {section.slice(0,-1).toLowerCase()}</button>}
      <button className="admin-refresh" onClick={load}>Refresh</button>
    </div>
    {error&&<div className="admin-error">{error}<button onClick={()=>setError('')}>Dismiss</button></div>}{notice&&<div className="admin-success">{notice}<button onClick={()=>setNotice('')}>Dismiss</button></div>}
    {section==='Notifications'&&<form className="admin-panel admin-feature-announcement" onSubmit={sendAnnouncement}><div><span className="admin-eyebrow">CUSTOMER COMMUNICATION</span><h3>Send an announcement</h3><p>This creates an in-app notification for active customers.</p></div><label>Title<input required maxLength="160" value={announcement.title} onChange={e=>setAnnouncement({...announcement,title:e.target.value})}/></label><label>Message<textarea required maxLength="500" value={announcement.message} onChange={e=>setAnnouncement({...announcement,message:e.target.value})}/></label><button className="admin-add">Send to customers</button></form>}
    {form&&<form className="admin-panel admin-feature-form" onSubmit={save}><div className="admin-panel-head"><div><span className="admin-eyebrow">{editing?'EDIT':'NEW'} {section.toUpperCase()}</span><h3>{editing?'Update':'Create'} {section.slice(0,-1).toLowerCase()}</h3></div><button type="button" onClick={()=>setForm(null)} aria-label="Close"><X size={18}/></button></div><div className="admin-feature-form-grid">{config[section].fields.map(([key,label,type='text',options])=><label key={key} className={type==='textarea'?'wide':''}>{label}{type==='textarea'?<textarea required={key!=='subtitle'} value={form[key]??''} onChange={e=>setForm({...form,[key]:e.target.value})}/>:type==='select'?<select value={form[key]} onChange={e=>setForm({...form,[key]:e.target.value})}>{options.map(x=><option key={x}>{x}</option>)}</select>:<input type={type} required={!['subtitle','startsAt','endsAt','maximumDiscountAmount','usageLimit'].includes(key)} min={type==='number'?0:undefined} step={type==='number'?'0.01':undefined} value={form[key]??''} onChange={e=>setForm({...form,[key]:e.target.value})}/>}</label>)}<label className="admin-form-check"><input type="checkbox" checked={Boolean(form.active)} onChange={e=>setForm({...form,active:e.target.checked})}/> Active</label></div><div className="admin-modal-actions"><button type="button" className="admin-cancel" onClick={()=>setForm(null)}>Cancel</button><button className="admin-add">Save</button></div></form>}
    {busy?<div className="admin-empty">Loading {section.toLowerCase()}…</div>:<div className="admin-panel admin-feature-table"><div className="admin-table-wrap"><table><thead><tr>{(section==='Collections'?['Collection','Products','Order','Status','Actions']:section==='Banners'?['Banner','Destination','Schedule','Status','Actions']:section==='Coupons'?['Coupon','Discount','Validity','Usage','Actions']:section==='Reviews'?['Review','Product','Rating','Status','Actions']:['Notification','Audience','Created']).map(x=><th key={x}>{x}</th>)}</tr></thead><tbody>{rows.length===0?<tr><td colSpan="6" className="admin-empty">No {section.toLowerCase()} found.</td></tr>:rows.map(row=><tr key={row.id}>
      {section==='Collections'&&<><td><b>{row.name}</b><small>{row.description}</small></td><td>{row.productIds?.length||0}</td><td>{row.displayOrder}</td><td><span className={`admin-badge ${row.active?'good':'bad'}`}>{row.active?'Active':'Inactive'}</span></td><td><RowActions onEdit={()=>beginEdit(row)} onDelete={()=>remove(row)} onToggle={()=>toggle(row)} active={row.active}/></td></>}
      {section==='Banners'&&<><td><b>{row.title}</b><small>{row.buttonText}</small></td><td>{row.destinationUrl}</td><td>{row.startsAt?new Date(row.startsAt).toLocaleString():'No start'}<small>{row.endsAt?new Date(row.endsAt).toLocaleString():'No end'}</small></td><td><span className={`admin-badge ${row.active?'good':'bad'}`}>{row.active?'Active':'Inactive'}</span></td><td><RowActions onEdit={()=>beginEdit(row)} onDelete={()=>remove(row)} onToggle={()=>toggle(row)} active={row.active}/></td></>}
      {section==='Coupons'&&<><td><b>{row.code}</b><small>{row.description}</small></td><td>{row.discountType==='PERCENTAGE'?`${row.discountValue}%`:new Intl.NumberFormat('en-IN',{style:'currency',currency:'INR'}).format(row.discountValue)}</td><td>{row.startsOn} – {row.expiresOn}<small>{row.active?'Active':'Inactive'}</small></td><td>{row.usedCount??0}{row.usageLimit?` / ${row.usageLimit}`:' / ∞'}</td><td><div className="admin-actions"><button onClick={()=>showUsage(row)} aria-label="View coupon usage"><Search size={14}/></button><button onClick={()=>beginEdit(row)} aria-label="Edit coupon"><Pencil size={14}/></button><button onClick={()=>remove(row)} aria-label="Delete coupon"><Trash2 size={14}/></button></div></td></>}
      {section==='Reviews'&&<><td><b>{row.title||'Customer review'}</b><small>{row.customerName}: {row.text||row.body||row.comment||row.reviewText}</small></td><td>{row.productName}</td><td>{'★'.repeat(Number(row.rating)||0)}</td><td><select className="admin-status-select" value={row.status} onChange={e=>moderate(row,e.target.value)}><option>PENDING</option><option>APPROVED</option><option>REJECTED</option></select></td><td><button className="admin-row-action" onClick={()=>admin.deleteAdminReview(row.id).then(load).catch(e=>setError(e.message))}>Delete</button></td></>}
      {section==='Notifications'&&<><td><b>{row.title}</b><small>{row.message}</small></td><td>{human(row.audience||'CUSTOMERS')}</td><td>{row.createdAt?new Date(row.createdAt).toLocaleString():'—'}</td></>}
    </tr>)}</tbody></table></div></div>}
    {couponUsage&&<div className="admin-modal-scrim" onMouseDown={e=>{if(e.target===e.currentTarget)setCouponUsage(null)}}><section className="admin-modal"><div className="admin-modal-head"><div><span className="admin-eyebrow">COUPON ACTIVITY</span><h3>{couponUsage.code} usage</h3></div><button onClick={()=>setCouponUsage(null)} aria-label="Close"><X size={18}/></button></div>{couponUsage.rows.length?<div className="admin-table-wrap"><table><thead><tr><th>Customer</th><th>Order</th><th>Discount</th><th>Status</th><th>Date</th></tr></thead><tbody>{couponUsage.rows.map(item=><tr key={item.id}><td>#{item.userId}</td><td>{item.orderId?`SI${item.orderId}`:'—'}</td><td>{new Intl.NumberFormat('en-IN',{style:'currency',currency:'INR'}).format(item.discount)}</td><td>{human(item.status)}</td><td>{item.createdAt?new Date(item.createdAt).toLocaleString():'—'}</td></tr>)}</tbody></table></div>:<p className="admin-empty">No coupon usage yet.</p>}</section></div>}
  </section>
}
function RowActions({onEdit,onDelete,onToggle,active}){return <div className="admin-actions"><button onClick={onEdit} aria-label="Edit"><Pencil size={14}/></button><button onClick={onToggle} aria-label={active?'Deactivate':'Activate'}>{active?<X size={15}/>:<Check size={15}/>}</button><button onClick={onDelete} aria-label="Delete"><Trash2 size={14}/></button></div>}
