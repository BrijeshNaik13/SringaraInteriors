import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { forgotPassword, resendVerification, resetPassword, verifyEmail, verifyResetOtp } from '../services/authService.js'
import { clearAccessToken } from '../services/api.js'

const MASK_EMAIL = value => { const [name, domain] = (value || '').split('@'); return name && domain ? `${name[0]}***@${domain}` : 'your email address' }
function FlowFrame({ eyebrow, title, description, children }) {
  return <main className="auth-flow"><Link className="auth-brand" to="/">SHRINGARA<small>INTERIORS</small></Link><section className="auth-flow-card"><span className="eyebrow">{eyebrow}</span><h1>{title}</h1><p>{description}</p>{children}</section></main>
}
function Message({ error, success }) { return <>{error && <p className="auth-error" role="alert">{error}</p>}{success && <p className="auth-success-note" role="status">{success}</p>}</> }
export function ForgotPasswordPage() {
  const [error,setError]=useState(''),[busy,setBusy]=useState(false);const navigate=useNavigate()
  const submit=async e=>{e.preventDefault();setBusy(true);setError('');const email=new FormData(e.currentTarget).get('email');try{await forgotPassword({email});sessionStorage.setItem('authEmail',email);sessionStorage.setItem('authPurpose','reset');navigate('/verify-otp')}catch(err){setError(err.message||'Unable to send the request. Try again.')}finally{setBusy(false)}}
  return <FlowFrame eyebrow="A FRESH START" title="Forgot your password?" description="Enter your registered email and we’ll send you a verification code."><Message error={error}/><form className="auth-flow-form" onSubmit={submit}><label>Email address<input name="email" type="email" required autoComplete="email"/></label><button className="button button-dark button-full" disabled={busy}>{busy?'SENDING…':'SEND VERIFICATION CODE'}</button></form><Link className="auth-flow-back" to="/login">Back to Login</Link></FlowFrame>
}

export function VerifyOtpPage() {
  const [error,setError]=useState(''),[success,setSuccess]=useState(''),[busy,setBusy]=useState(false);const navigate=useNavigate();const email=sessionStorage.getItem('authEmail')||'';const purpose=sessionStorage.getItem('authPurpose')||'reset'
  const submit=async e=>{e.preventDefault();setBusy(true);setError('');const otp=new FormData(e.currentTarget).get('otp');try{if(purpose==='email'){await verifyEmail({email,otp});setSuccess('Email verified successfully. Please log in.');setTimeout(()=>navigate('/login',{replace:true,state:{registrationSuccess:true}}),900)}else{const result=await verifyResetOtp({email,otp});sessionStorage.setItem('resetToken',result.resetToken);navigate('/reset-password')}}catch(err){setError(err.message||'Unable to verify this code.')}finally{setBusy(false)}}
  const resend=async()=>{setError('');try{if(purpose==='email')await resendVerification({email});else await forgotPassword({email});setSuccess('A new verification code has been sent.')}catch(err){setError(err.message||'Unable to resend the code.')}}
  return <FlowFrame eyebrow="CHECK YOUR INBOX" title={purpose==='email'?'Verify your email':'Verify your email'} description={`We’ve sent a 6-digit verification code to ${MASK_EMAIL(email)}.`}><Message error={error} success={success}/><form className="auth-flow-form" onSubmit={submit}><label>6-digit code<input name="otp" inputMode="numeric" pattern="[0-9]{6}" maxLength="6" required autoComplete="one-time-code"/></label><button className="button button-dark button-full" disabled={busy}>{busy?'VERIFYING…':purpose==='email'?'VERIFY EMAIL':'VERIFY CODE'}</button></form><button className="auth-flow-resend" onClick={resend}>Didn’t receive it? Resend code</button></FlowFrame>
}

export function VerifyEmailPage() { return <VerifyOtpPage/> }

export function ResetPasswordPage() {
  const [error,setError]=useState(''),[success,setSuccess]=useState(false),[busy,setBusy]=useState(false);const navigate=useNavigate();const token=sessionStorage.getItem('resetToken')
  const submit=async e=>{e.preventDefault();setError('');const data=new FormData(e.currentTarget);if(data.get('password')!==data.get('confirmPassword')){setError('Your passwords do not match.');return}setBusy(true);try{await resetPassword({resetToken:token,password:data.get('password')});sessionStorage.removeItem('resetToken');clearAccessToken();setSuccess(true)}catch(err){setError(err.message||'Unable to reset your password.')}finally{setBusy(false)}}
  return <FlowFrame eyebrow="A NEW BEGINNING" title={success?'Password reset successfully.':'Create a new password'} description={success?'Your password has been updated. You can now sign in with it.':'Choose a new password with at least 10 characters.'}>{success?<Link className="button button-dark button-full" to="/login">GO TO LOGIN</Link>:<><Message error={error}/><form className="auth-flow-form" onSubmit={submit}><label>New password<input name="password" type="password" minLength="10" maxLength="72" required autoComplete="new-password"/></label><label>Confirm password<input name="confirmPassword" type="password" minLength="10" maxLength="72" required autoComplete="new-password"/></label><small>Use at least 10 characters. Passwords must match.</small><button className="button button-dark button-full" disabled={busy}>{busy?'UPDATING…':'RESET PASSWORD'}</button></form></>}</FlowFrame>
}
