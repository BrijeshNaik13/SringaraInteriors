import { useState } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { ArrowLeft, ArrowRight, ShieldCheck } from 'lucide-react'
import { login as loginAccount, logout } from '../services/authService.js'
import { isAdmin } from '../services/adminService.js'
import './admin-auth.css'

export default function AdminLoginPage(){
  const [busy,setBusy]=useState(false),[error,setError]=useState('')
  const navigate=useNavigate(),location=useLocation()
  if(isAdmin())return <Navigate to="/admin" replace/>
  const submit=async event=>{
    event.preventDefault();setBusy(true);setError('')
    const fields=new FormData(event.currentTarget)
    try{
      const session=await loginAccount({email:fields.get('email'),password:fields.get('password')})
      if(session?.account?.role!=='ADMIN'){
        logout()
        setError('Administrator access required.')
        return
      }
      navigate(location.state?.from?.pathname?.startsWith('/admin/')?location.state.from.pathname:'/admin',{replace:true})
    }catch(err){setError(err.status===401?'Invalid email or password.':err.message||'Unable to sign in. Please try again.')}
    finally{setBusy(false)}
  }
  return <main className="admin-auth-page"><section className="admin-auth-visual"><div className="admin-auth-orb admin-auth-orb-one"/><div className="admin-auth-orb admin-auth-orb-two"/><div className="admin-auth-brand-mark">S</div><span className="admin-auth-wordmark">SHRINGARA<small>INTERIORS</small></span><div className="admin-auth-visual-copy"><span>THE ADMINISTRATOR PORTAL</span><h1>Thoughtful spaces.<br/><em>Considered business.</em></h1><p>A private workspace for the people who bring the Shringara experience to life.</p></div><span className="admin-auth-visual-foot">SECURE STORE MANAGEMENT <i/></span></section><section className="admin-auth-panel"><Link className="admin-auth-back" to="/"><ArrowLeft size={14}/> Back to storefront</Link><div className="admin-auth-card"><div className="admin-auth-icon"><ShieldCheck size={21}/></div><span className="admin-auth-eyebrow">SHRINGARA INTERIORS · ADMIN PORTAL</span><h2>Welcome back.</h2><p>Sign in with your administrator account to manage the store.</p>{error&&<div className="admin-auth-error" role="alert">{error}</div>}<form onSubmit={submit}><label>Email address<input name="email" type="email" placeholder="admin@shringara.in" required autoComplete="username"/></label><label>Password<input name="password" type="password" placeholder="Enter your password" required autoComplete="current-password"/></label><button type="submit" disabled={busy}>{busy?'VERIFYING ACCESS':'ADMIN LOGIN'}<ArrowRight size={16}/></button></form><div className="admin-auth-secure"><span/> Secure administrator access <span/></div></div><span className="admin-auth-panel-foot">SHRINGARA INTERIORS <i>·</i> ADMINISTRATION</span></section></main>
}

export function AdminAccessDenied({onSwitchAccount}){
  return <main className="admin-denied-page"><div className="admin-denied-card"><div className="admin-auth-icon"><ShieldCheck size={21}/></div><span className="admin-auth-eyebrow">ADMIN PORTAL</span><h1>Access restricted.</h1><p>This account does not have administrator access. Sign in with an administrator account to continue.</p><button onClick={onSwitchAccount}>Switch account <ArrowRight size={15}/></button><Link to="/">Return to storefront</Link></div></main>
}
