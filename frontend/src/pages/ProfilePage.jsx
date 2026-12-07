import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ArrowRight } from 'lucide-react'
import { Breadcrumb } from '../components/Storefront.jsx'
import { logout } from '../services/authService.js'
import { getProfile } from '../services/profileService.js'
import './profile.css'

export default function ProfilePage() {
  const [profile, setProfile] = useState(null)
  const [error, setError] = useState('')
  const navigate = useNavigate()
  useEffect(() => {
    let current = true
    getProfile().then(data => { if (current) setProfile(data) }).catch(err => {
      if (!current) return
      if (err.status === 401) { logout(); navigate('/login', { replace: true, state: { sessionExpired: true } }); return }
      setError('We could not load your profile right now. Please try again.')
    })
    return () => { current = false }
  }, [navigate])
  const signOut = () => { setProfile(null); logout(); navigate('/login', { replace: true }) }
  return <main className="profile-page section-pad"><Breadcrumb items={[{label:'My profile'}]}/><div className="profile-heading"><span className="eyebrow">A PLACE THAT’S YOURS</span><h1>My <em>profile.</em></h1><p>Your account details, all in one place.</p></div>{error ? <div className="profile-card profile-message" role="alert"><p>{error}</p><button className="button button-outline" onClick={() => window.location.reload()}>TRY AGAIN</button></div> : !profile ? <div className="profile-card profile-message" role="status"><span className="eyebrow">YOUR ACCOUNT</span><p>Loading profile…</p></div> : <section className="profile-card"><div className="profile-card-top"><div><span className="eyebrow">ACCOUNT DETAILS</span><h2>{profile.name}</h2></div><span className="profile-status"><i/>{profile.status}</span></div><dl className="profile-details"><div><dt>Name</dt><dd>{profile.name}</dd></div><div><dt>Email</dt><dd>{profile.email}</dd></div><div><dt>Role</dt><dd>{profile.role}</dd></div><div><dt>Account status</dt><dd>{profile.status}</dd></div></dl><div className="profile-actions"><span>Your Shringara account</span><button className="button button-dark" onClick={signOut}>SIGN OUT <ArrowRight size={16}/></button></div></section>}</main>
}
