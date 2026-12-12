import { useCallback, useEffect, useState } from 'react'
import { parseAuthResponse } from './authResponse.js'
import { canUseFreeTreatment } from './userBenefits.js'

const tk = () => localStorage.getItem('tk')
const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/+$/, '')
async function api(path, { method = 'GET', body } = {}) {
  let r
  try {
    r = await fetch(`${API_BASE_URL}/api${path}`, {
      method, body: body ? JSON.stringify(body) : undefined,
      headers: { 'Content-Type': 'application/json', ...(tk() ? { Authorization: 'Bearer ' + tk() } : {}) },
    })
  } catch {
    throw new Error('Connessione non disponibile. Controlla la rete e riprova.')
  }
  const d = await r.json().catch(() => ({}))
  if (!r.ok) throw new Error(d.message || 'Errore, riprova')
  return d
}
const eur = n => n + ' €'
const dur = m => (m >= 60 ? `${Math.floor(m / 60)} h${m % 60 ? ' ' + (m % 60) + ' min' : ''}` : `${m} min`)
const when = s => new Date(s).toLocaleString('it-IT', { weekday: 'long', day: 'numeric', month: 'long', hour: '2-digit', minute: '2-digit' })
const today = () => new Date().toLocaleDateString('sv')
const STATUS = { PENDING: 'In attesa di conferma', BOOKED: 'Confermata', DONE: 'Completata', CANCELLED: 'Annullata', NOSHOW: 'Non presentata' }
const calendarDate = value => new Date(value).toISOString().replaceAll('-', '').replaceAll(':', '').replace(/\.\d{3}Z$/, 'Z')
const addToCalendar = booking => {
  const escape = value => String(value || '').replaceAll('\\', '\\\\').replaceAll(';', '\\;').replaceAll(',', '\\,').replaceAll('\n', '\\n')
  const text = ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//Very Nails//Prenotazioni//IT', 'BEGIN:VEVENT', `UID:verynails-${booking.id}@verynails`, `DTSTAMP:${calendarDate(new Date())}`, `DTSTART:${calendarDate(booking.start)}`, `DTEND:${calendarDate(booking.end)}`, `SUMMARY:${escape(`Very Nails · ${booking.service}`)}`, `DESCRIPTION:${escape(`${booking.extras || ''}${booking.price ? ` · ${booking.price} €` : ''} · Promemoria appuntamento`)}`, 'BEGIN:VALARM', 'TRIGGER:-P1D', 'ACTION:DISPLAY', 'DESCRIPTION:Domani hai un appuntamento da Very Nails', 'END:VALARM', 'END:VEVENT', 'END:VCALENDAR'].join('\r\n')
  const url = URL.createObjectURL(new Blob([text], { type: 'text/calendar;charset=utf-8' }))
  const link = document.createElement('a'); link.href = url; link.download = `very-nails-${booking.start.slice(0, 10)}.ics`; document.body.appendChild(link); link.click(); link.remove(); window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

const Brand = () => <div className="brand"><img src="/verynails-logo.jpeg" alt="" /><div><strong>Very Nails</strong><span>by Veronica Montorselli</span></div></div>

function NavIcon({ name }) {
  const paths = {
    agenda: <><rect x="3" y="5" width="18" height="16" rx="3" /><path d="M16 3v4M8 3v4M3 10h18" /></>,
    customers: <><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8ZM22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75" /></>,
    account: <><circle cx="12" cy="8" r="4" /><path d="M5 21a7 7 0 0 1 14 0" /></>,
    book: <><path d="m12 3 1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8L12 3Z" /><path d="m19 15 .9 2.1L22 18l-2.1.9L19 21l-.9-2.1L16 18l2.1-.9L19 15Z" /></>,
    mine: <><rect x="4" y="4" width="16" height="17" rx="3" /><path d="M8 2v4M16 2v4M4 9h16M8 13h3M8 17h7" /></>,
    card: <><path d="M20 12v8H4v-8M2 7h20v5H2zM12 7v13" /><path d="M12 7H7.5a2.5 2.5 0 1 1 2.3-3.5L12 7Zm0 0h4.5a2.5 2.5 0 1 0-2.3-3.5L12 7Z" /></>,
  }
  return <svg className="nav-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{paths[name]}</svg>
}

function usePwaInstall() {
  const isStandalone = () => window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true
  const [prompt, setPrompt] = useState(null), [installed, setInstalled] = useState(isStandalone)
  useEffect(() => {
    const available = event => { event.preventDefault(); setPrompt(event) }
    const completed = () => { setInstalled(true); setPrompt(null) }
    window.addEventListener('beforeinstallprompt', available)
    window.addEventListener('appinstalled', completed)
    return () => { window.removeEventListener('beforeinstallprompt', available); window.removeEventListener('appinstalled', completed) }
  }, [])
  return { prompt, installed, clearPrompt: () => setPrompt(null) }
}

function InstallApp({ install }) {
  const [instructions, setInstructions] = useState(false)
  const ios = /iPhone|iPad|iPod/i.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1)
  if (install.installed) return null
  const action = async () => {
    if (!install.prompt) { setInstructions(open => !open); return }
    try { await install.prompt.prompt(); await install.prompt.userChoice; install.clearPrompt() }
    catch { setInstructions(true); install.clearPrompt() }
  }
  return <section className="install-card"><span className="install-glyph" aria-hidden="true">↗</span><div className="install-copy"><b>Very Nails, sempre a portata di mano</b><p className="mu">Aggiungi l’app alla schermata Home per aprirla più velocemente.</p>
    {instructions && <p className="install-steps">{ios ? <>In Safari tocca <b>Condividi</b>, poi <b>Aggiungi alla schermata Home</b> e conferma con <b>Aggiungi</b>.</> : <>Apri questa pagina in {/Android/i.test(navigator.userAgent) ? 'Chrome' : 'Chrome o Edge'} e scegli <b>Installa app</b> dal menu del browser.</>}</p>}
  </div><button type="button" className="o install-action" onClick={action}>{install.prompt ? 'Installa' : ios ? 'Come fare' : instructions ? 'Nascondi' : 'Istruzioni'}</button></section>
}

function Auth({ onDone, install }) {
  const [reg, setReg] = useState(false), [forgot, setForgot] = useState(false), [f, setF] = useState({ name: '', phone: '', identifier: '', email: '', password: '' }), [err, setErr] = useState(''), [notice, setNotice] = useState(''), [busy, setBusy] = useState(false)
  const set = k => e => setF({ ...f, [k]: e.target.value })
  const go = async () => {
    setBusy(true); setErr(''); setNotice('')
    try {
      if (forgot) { await api('/auth/password/forgot', { method: 'POST', body: { email: f.email } }); setNotice('Se l’indirizzo è associato a un account, riceverai un link per reimpostare la password.'); }
      else {
        const d = await api(reg ? '/auth/register' : '/auth/login', { method: 'POST', body: reg ? f : { identifier: f.identifier.trim(), password: f.password } })
        const { token, user } = parseAuthResponse(d)
        onDone(token, user)
      }
    }
    catch (e) { setErr(e.message) }
    setBusy(false)
  }
  return <main className="auth-main"><Brand />
    <h2>{forgot ? 'Recupera la password' : reg ? 'Crea il tuo account' : 'Accedi'}</h2>
    {reg && <><label htmlFor="auth-name">Nome e cognome</label><input id="auth-name" autoComplete="name" placeholder="Es. Maria Rossi" value={f.name} onChange={set('name')} /></>}
    {!forgot && <><label htmlFor="auth-identifier">{reg ? 'Telefono' : 'Telefono o email'}</label><input id="auth-identifier" type="text" inputMode={reg ? 'tel' : 'text'} autoComplete={reg ? 'tel' : 'username'} autoCapitalize="none" autoCorrect="off" spellCheck="false" placeholder={reg ? 'Il tuo numero di telefono' : 'Inserisci telefono o email'} value={reg ? f.phone : f.identifier} onChange={e => setF({ ...f, [reg ? 'phone' : 'identifier']: e.target.value })} onKeyDown={e => e.key === 'Enter' && go()} /></>}
    {(reg || forgot) && <><label htmlFor="auth-email">Email</label><input id="auth-email" type="email" autoComplete="email" inputMode="email" placeholder={reg ? 'La tua email per le comunicazioni' : 'L’email associata all’account'} value={f.email} onChange={set('email')} onKeyDown={e => e.key === 'Enter' && go()} /></>}
    {!forgot && <><label htmlFor="auth-password">Password</label><input id="auth-password" type="password" autoComplete={reg ? 'new-password' : 'current-password'} placeholder={reg ? 'Almeno 10 caratteri' : 'La tua password'} value={f.password} onChange={set('password')} onKeyDown={e => e.key === 'Enter' && go()} /></>}
    {err && <div className="err">{err}</div>}
    {notice && <p className="notice" role="status">{notice}</p>}
    <button type="button" style={{ width: '100%', marginTop: 8 }} disabled={busy} onClick={go}>{busy ? 'Attendi…' : forgot ? 'Invia link di recupero' : reg ? 'Crea account' : 'Accedi'}</button>
    {!reg && !forgot && <p className="mu" style={{ textAlign: 'center' }}><a href="#" onClick={e => { e.preventDefault(); setForgot(true); setErr(''); setNotice('') }}>Password dimenticata?</a></p>}
    <p className="mu" style={{ textAlign: 'center' }}>
      {forgot ? 'Ti ricordi la password?' : reg ? 'Hai già un account?' : 'Prima volta qui?'}{' '}
      <a href="#" onClick={e => { e.preventDefault(); setForgot(false); setReg(forgot ? false : !reg); setErr(''); setNotice('') }}>{forgot || reg ? 'Accedi' : 'Registrati'}</a>
    </p>
    <InstallApp install={install} />
  </main>
}

function PasswordReset({ token, onDone }) {
  const [password, setPassword] = useState(''), [error, setError] = useState(''), [busy, setBusy] = useState(false), [complete, setComplete] = useState(false)
  const submit = async () => {
    setBusy(true); setError('')
    try { await api('/auth/password/reset', { method: 'POST', body: { token, password } }); setComplete(true) }
    catch (e) { setError(e.message) }
    setBusy(false)
  }
  if (complete) return <main className="auth-main"><Brand /><h2>Password aggiornata</h2><p className="mu">Ora puoi accedere con la nuova password.</p><button style={{ width: '100%' }} onClick={onDone}>Vai all’accesso</button></main>
  return <main className="auth-main"><Brand /><h2>Imposta una nuova password</h2>
    <input type="password" autoComplete="new-password" placeholder="Nuova password (almeno 10 caratteri)" value={password} onChange={e => setPassword(e.target.value)} onKeyDown={e => e.key === 'Enter' && submit()} />
    {error && <div className="err">{error}</div>}
    <button style={{ width: '100%' }} disabled={busy} onClick={submit}>Salva la nuova password</button>
    <p className="mu" style={{ textAlign: 'center', marginTop: 12 }}><a href={window.location.pathname}>Torna all’accesso</a></p>
  </main>
}

function Book({ cat, user, done }) {
  const [sid, setSid] = useState(null), [step, setStep] = useState(1), [ex, setEx] = useState({}), [date, setDate] = useState(today()), [slots, setSlots] = useState([]), [slotsBusy, setSlotsBusy] = useState(false), [slotsError, setSlotsError] = useState(''), [slot, setSlot] = useState(null), [err, setErr] = useState(''), [busy, setBusy] = useState(false)
  const svc = cat.services.find(s => s.id === sid)
  let m = svc?.minutes || 0, p = svc?.price || 0
  for (const x of cat.extras) { const q = ex[x.id] || 0; m += x.minutes * q; p += x.price * q }
  if (svc) m = Math.min(m, svc.id.startsWith('ric') ? 120 : svc.id.startsWith('rit') ? 80 : 999)
  const free = svc && canUseFreeTreatment(user), total = free ? p - svc.price : p
  const load = useCallback(() => {
    if (!svc) return
    setSlotsBusy(true)
    setSlotsError('')
    api(`/slots?date=${date}&minutes=${m}`).then(setSlots).catch(e => { setSlots([]); setSlotsError(e.message) }).finally(() => setSlotsBusy(false))
  }, [sid, date, m])
  useEffect(() => { setSlot(null); load() }, [load])
  const go = async () => {
    setBusy(true); setErr('')
    try { await api('/bookings', { method: 'POST', body: { serviceId: sid, extras: ex, start: `${date}T${slot}` } }); done() }
    catch (e) { setErr(e.message); setSlot(null); load() }
    setBusy(false)
  }
  const bump = (x, d) => setEx({ ...ex, [x.id]: Math.max(0, Math.min(x.maxQty, (ex[x.id] || 0) + d)) })
  return <main className="booking-layout"><Brand /><div className="page-intro"><span className="eyebrow">PRENOTAZIONE ONLINE</span><h2>Ciao {user.name.split(' ')[0]}, cosa facciamo?</h2><p className="mu">Completa questi tre passaggi: al resto pensiamo noi.</p></div>
    {free && <div className="sum gift-banner"><span aria-hidden="true">✦</span><div><b>Il tuo prossimo trattamento è in omaggio</b><div className="mu">Hai completato la tessera fidelity.</div></div></div>}
    <ol className="booking-progress" aria-label="Passaggi della prenotazione">{['Trattamento', 'Extra', 'Giorno e ora'].map((label, index) => <li className={step === index + 1 ? 'current' : step > index + 1 ? 'complete' : ''} key={label}><span>{step > index + 1 ? '✓' : index + 1}</span><b>{label}</b></li>)}</ol>
    {step === 1 && <>
      <div className="step-title"><div><h3>Scegli il trattamento</h3><p className="mu">Seleziona quello che preferisci.</p></div></div>
      <div className="service-grid">{['Ricostruzione', 'Ritocco mensile', 'Altri servizi'].map(g => <section className="service-group" key={g}>
        <h3>{g}</h3>
        {cat.services.filter(s => s.group === g).map(s => <button type="button" key={s.id} aria-pressed={sid === s.id} className={'opt' + (sid === s.id ? ' on' : '')} onClick={() => { setSid(s.id); setErr('') }}>
          <span><b>{s.name}</b><br /><span className="mu">{[s.note, dur(s.minutes)].filter(Boolean).join(' · ')}</span></span><span className="price">{eur(s.price)}</span></button>)}
      </section>)}</div>
      <div className="booking-next"><span className="mu">{svc ? `${svc.name} · da ${eur(svc.price)}` : 'Scegli un trattamento per continuare'}</span><button disabled={!svc} onClick={() => setStep(2)}>Continua <span aria-hidden="true">→</span></button></div>
    </>}
    {step === 2 && svc && <>
      <section className="booking-section"><div className="step-title"><div><h3>Vuoi aggiungere qualcosa?</h3><p className="mu">Gli extra sono facoltativi.</p></div></div>
      {cat.extras.map(x => <div className="card row extra-row" key={x.id}>
        <span><b>{x.name}</b><br /><span className="mu">{[x.note, x.price ? '+' + eur(x.price) : '', '+' + x.minutes + ' min'].filter(Boolean).join(' · ')}</span></span>
        {x.price === 0 && x.note?.toLowerCase().includes('prezzo da definire') ? <span className="mu">Da concordare in negozio</span> : x.maxQty === 1 ? <button type="button" aria-pressed={!!ex[x.id]} className={ex[x.id] ? '' : 'o'} onClick={() => bump(x, ex[x.id] ? -1 : 1)}>{ex[x.id] ? 'Aggiunto ✓' : 'Aggiungi'}</button>
          : <span className="qty"><button type="button" className="o" aria-label={`Rimuovi ${x.name}`} onClick={() => bump(x, -1)}>−</button><span aria-live="polite">{ex[x.id] || 0}</span><button type="button" className="o" aria-label={`Aggiungi ${x.name}`} onClick={() => bump(x, 1)}>+</button></span>}
      </div>)}
      </section><div className="choice-total"><div><b>Il tuo trattamento</b><span>{dur(m)}{free ? ' · servizio base omaggio' : ''}</span></div><strong>{eur(total)}</strong></div><div className="booking-next"><button className="o" onClick={() => setStep(1)}>← Indietro</button><button onClick={() => setStep(3)}>Scegli giorno e ora →</button></div>
    </>}
    {step === 3 && svc && <>
      <section className="booking-section"><div className="step-title"><div><h3>Quando ti fa comodo?</h3><p className="mu">Gli orari si aggiornano in base al trattamento scelto.</p></div></div>
      <label htmlFor="booking-date">Giorno dell’appuntamento</label><input id="booking-date" type="date" min={today()} value={date} onChange={e => { setDate(e.target.value); setSlot(null); setErr('') }} />
      <div className="slots" aria-label="Orari disponibili">{slotsBusy ? <p className="mu slots-message"><span className="spinner" /> Cerco gli orari disponibili…</p> : slotsError ? <div className="slots-message slots-error"><span>{slotsError}</span><button type="button" className="o" onClick={load}>Riprova</button></div> : slots.length ? slots.map(s => <button type="button" key={s} aria-pressed={slot === s} className={slot === s ? 'on' : ''} onClick={() => { setSlot(s); setErr('') }}>{s}</button>)
        : <p className="mu slots-message">Non ci sono orari liberi in questa giornata. Prova con un’altra data.</p>}</div>
      <div className="booking-summary"><div><span className="eyebrow">RIEPILOGO</span><b>{svc.name}{free ? ' · omaggio' : ''}</b><span>{date.split('-').reverse().join('/')} {slot ? `alle ${slot}` : '· scegli un orario'}</span><span>{dur(m)} · {eur(total)}</span></div><button disabled={!slot || busy || slotsBusy} onClick={go}>{busy ? 'Invio…' : 'Invia richiesta'}</button></div>
      <p className="mu booking-reassurance">La richiesta diventa confermata quando il negozio accetta l’orario. Se serve, Veronica ti contatterà per concordare una modifica.</p>
      {err && <div className="err" role="alert">{err}</div>}
      <button className="o" onClick={() => setStep(2)}>← Modifica trattamento o extra</button>
      </section>
    </>}
  </main>
}

function Mine({ refresh, store, onBook }) {
  const [list, setList] = useState(null), [error, setError] = useState('')
  const load = () => { setError(''); api('/bookings/mine').then(setList).catch(e => setError(e.message)) }
  useEffect(() => { load() }, [])
  const cancel = async id => { if (confirm('Annullare la prenotazione?')) { try { await api('/bookings/' + id, { method: 'DELETE' }); load(); refresh() } catch (e) { setError(e.message) } } }
  const upcoming = list?.filter(b => ['PENDING', 'BOOKED'].includes(b.status) && new Date(b.start) >= new Date()).sort((a, b) => new Date(a.start) - new Date(b.start))[0]
  return <main><Brand /><p className="eyebrow">IL TUO SPAZIO</p><h2>Le mie prenotazioni</h2>
    {upcoming && <section className="upcoming"><span className="upcoming-kicker">IL PROSSIMO APPUNTAMENTO</span><h3>{upcoming.service}</h3><p>{when(upcoming.start)}</p><span className="badge">{STATUS[upcoming.status]}</span><div className="row upcoming-actions"><button onClick={() => addToCalendar(upcoming)}>＋ Aggiungi al calendario</button>{(store?.phone || store?.email) && <button className="o" onClick={() => { const phone = store?.phone?.replace(/[^0-9+]/g, ''); const message = encodeURIComponent(`Ciao Veronica, vorrei chiedere di spostare il mio appuntamento del ${when(upcoming.start)} (${upcoming.service}).`); if (phone) window.open(`https://wa.me/${phone.replace(/^\+/, '')}?text=${message}`, '_blank', 'noopener,noreferrer'); else window.location.href = `mailto:${store.email}?subject=${encodeURIComponent('Richiesta spostamento appuntamento')}&body=${message}` }}>Chiedi di spostarlo</button>}</div><p className="mu">Il promemoria viene salvato nel calendario del tuo telefono.</p></section>}
    {error && <div className="inline-error" role="alert"><span>{error}</span><button className="o" onClick={load}>Riprova</button></div>}
    {!list && !error ? <div className="loading-card"><span className="spinner" />Sto caricando le tue prenotazioni…</div> : list && !list.length ? <div className="empty-state"><span className="empty-icon">✦</span><h3>Ancora nessun appuntamento</h3><p className="mu">Quando prenoti, troverai qui tutti i dettagli.</p><button onClick={onBook}>Prenota un trattamento</button></div> : list &&
      list.map(b => <div className="card" key={b.id}>
        <div className="row"><h3>{b.service}</h3><span className="badge">{STATUS[b.status]}</span></div>
        <div>{when(b.start)}</div>{b.extras && <div className="mu">{b.extras}</div>}
        <div className="price">{b.free ? 'Servizio gratis · ' : ''}{eur(b.price)}</div>
        {b.status === 'BOOKED' && <button className="o" style={{ marginTop: 8 }} onClick={() => addToCalendar(b)}>Aggiungi al calendario</button>}
        {(b.status === 'BOOKED' || b.status === 'PENDING') && <button className="o" style={{ marginTop: 8 }} onClick={() => cancel(b.id)}>Annulla</button>}
      </div>)}
  </main>
}

function Card({ user }) {
  const full = user.stamps >= user.goal
  const freeEligible = canUseFreeTreatment(user)
  const freeBooked = full && !freeEligible
  return <main><Brand /><h2>Fidelity card</h2>
    <div className="fid">
      <div className="mu">{user.name}</div>
      <div className="stamps">{Array.from({ length: user.goal }, (_, i) => <div key={i} className={'st' + (i < user.stamps ? ' on' : '')}>{i < user.stamps ? '✓' : ''}</div>)}
        <div className={'st gift' + (full ? ' on' : '')}>🎁</div></div>
      <h3>{freeEligible ? 'Il prossimo trattamento è gratis!' : freeBooked ? 'Hai già un trattamento omaggio in prenotazione' : `Ancora ${user.goal - user.stamps} per il trattamento gratis`}</h3>
      <p className="mu">Ogni trattamento completato aggiunge un timbro. Dopo {user.goal} timbri, il successivo è in omaggio.</p>
      <p className="mu">{user.totalVisits} visite · {user.freeUsed} gratis usati</p>
    </div></main>
}

function Account({ user, refresh, onLogout, install }) {
  const [email, setEmail] = useState(user.email || ''), [oldPw, setOldPw] = useState(''), [newPw, setNewPw] = useState(''), [msg, setMsg] = useState('')
  const saveEmail = async () => { try { await api('/me/email', { method: 'PUT', body: { email } }); await refresh(); setMsg('Email aggiornata.') } catch (e) { setMsg(e.message) } }
  const savePassword = async () => { try { const result = await api('/me/password', { method: 'PUT', body: { currentPassword: oldPw, newPassword: newPw } }); if (result.token) localStorage.setItem('tk', result.token); setOldPw(''); setNewPw(''); setMsg('Password aggiornata.') } catch (e) { setMsg(e.message) } }
  return <main><Brand /><p className="eyebrow">IMPOSTAZIONI PERSONALI</p><h2>Account</h2><div className="card"><b>{user.name}</b><div className="mu">{user.phone}</div>
    <label>Email per le comunicazioni</label><input type="email" value={email} onChange={e => setEmail(e.target.value)} /><button className="o" onClick={saveEmail}>Aggiorna email</button>
    <h3 style={{ marginTop: 18 }}>Cambia password</h3><input type="password" placeholder="Password attuale" value={oldPw} onChange={e => setOldPw(e.target.value)} />
    <input type="password" placeholder="Nuova password (almeno 10 caratteri)" value={newPw} onChange={e => setNewPw(e.target.value)} /><button onClick={savePassword}>Aggiorna password</button>
    {msg && <p className="mu" role="status">{msg}</p>}</div><InstallApp install={install} /><div className="account-actions"><button className="o logout" onClick={onLogout}>Esci dall’account</button></div></main>
}

function StoreInfo({ info }) {
  if (!info) return null
  return <section className="storeinfo"><b>{info.name}</b>{info.address && <div>{info.address}</div>}{info.phone && <div><a href={'tel:' + info.phone}>{info.phone}</a></div>}{info.email && <div><a href={'mailto:' + info.email}>{info.email}</a></div>}
    <div>{info.cancellation}</div>{info.privacy && <a href={info.privacy} target="_blank" rel="noreferrer">Informativa privacy</a>}</section>
}

function Agenda() {
  const [date, setDate] = useState(today()), [list, setList] = useState(null), [pend, setPend] = useState([]), [ed, setEd] = useState(null), [closures, setClosures] = useState([]), [error, setError] = useState('')
  const load = () => { setError(''); setList(null); setPend([]); setClosures([]); Promise.all([api('/admin/agenda?date=' + date), api('/admin/pending'), api('/admin/closures')]).then(([agenda, pending, closed]) => { setList(agenda); setPend(pending); setClosures(closed) }).catch(e => setError(e.message)) }
  useEffect(() => { load() }, [date])
  const call = async (id, a, body) => { try { await api(`/admin/bookings/${id}/${a}`, { method: 'POST', body: body || {} }); setEd(null) } catch (e) { alert(e.message) } load() }
  const rej = id => confirm('Rifiutare / annullare?') && api('/bookings/' + id, { method: 'DELETE' }).then(load)
  const isClosed = closures.some(c => c.date === date)
  const toggleClosure = async () => { try { if (isClosed) await api('/admin/closures/' + date, { method: 'DELETE' }); else await api('/admin/closures/' + date, { method: 'PUT', body: { note: prompt('Motivo della chiusura (facoltativo)') || 'Chiusura' } }); load() } catch (e) { alert(e.message) } }
  const Item = b => <div className="card" key={b.id}>
    <div className="row"><h3>{b.start.slice(11, 16)}–{b.end.slice(11, 16)} · {b.customer}</h3><span className="badge">{STATUS[b.status]}</span></div>
    <div className="mu">{new Date(b.start).toLocaleDateString('it-IT', { weekday: 'long', day: 'numeric', month: 'long' })} · {dur(b.minutes)}</div>
    <div>{b.service}{b.extras ? ' + ' + b.extras : ''}</div>
    <div className="mu"><a href={'tel:' + b.phone} style={{ color: 'inherit' }}>{b.phone}</a> · {b.free ? 'GRATIS (fidelity) + extra ' : ''}{eur(b.price)}</div>
    {ed?.id === b.id ? <div style={{ marginTop: 8 }}>
      <div className="row"><input type="date" value={ed.date} onChange={e => setEd({ ...ed, date: e.target.value })} /><input type="time" step="1800" value={ed.time} onChange={e => setEd({ ...ed, time: e.target.value })} /></div>
      <div className="row"><span className="mu">Durata (minuti)</span><input type="number" min="5" step="5" style={{ width: 100 }} value={ed.minutes} onChange={e => setEd({ ...ed, minutes: e.target.value })} /></div>
      <div className="row" style={{ justifyContent: 'flex-start', marginTop: 6 }}>
        <button onClick={() => call(b.id, 'confirm', { start: `${ed.date}T${ed.time}`, minutes: Number(ed.minutes) })}>Salva e conferma</button>
        <button className="o" onClick={() => setEd(null)}>Chiudi</button></div>
    </div> : (b.status === 'PENDING' || b.status === 'BOOKED') && <div className="row" style={{ marginTop: 8, justifyContent: 'flex-start', flexWrap: 'wrap' }}>
      {b.status === 'PENDING' ? <button onClick={() => call(b.id, 'confirm')}>✓ Conferma</button> : <button onClick={() => call(b.id, 'done')}>✓ Fatto</button>}
      <button className="o" onClick={() => setEd({ id: b.id, date: b.start.slice(0, 10), time: b.start.slice(11, 16), minutes: b.minutes })}>Modifica</button>
      {b.status === 'BOOKED' && <button className="o" onClick={() => call(b.id, 'noshow')}>Non venuta</button>}
      <button className="o" onClick={() => rej(b.id)}>{b.status === 'PENDING' ? 'Rifiuta' : 'Annulla'}</button></div>}
  </div>
  return <main><Brand />
    {error && <div className="inline-error" role="alert"><span>{error}</span><button className="o" onClick={load}>Ricarica</button></div>}
    {pend.length > 0 && <><h2>Da confermare ({pend.length})</h2>{pend.map(Item)}</>}
    <h2>Agenda</h2>
    <input type="date" value={date} onChange={e => setDate(e.target.value)} />
    <button className="o" onClick={toggleClosure}>{isClosed ? 'Riapri questa giornata' : 'Segna come giornata di chiusura'}</button>
    {isClosed && <div className="sum">Giornata chiusa · {closures.find(c => c.date === date)?.note}</div>}
    {!list && !error ? <div className="loading-card"><span className="spinner" />Carico l’agenda…</div> : list && !list.filter(b => b.status !== 'PENDING').length ? <div className="empty-state compact-empty"><h3>Giornata libera</h3><p className="mu">Non ci sono appuntamenti confermati per questa data.</p></div> : list?.filter(b => b.status !== 'PENDING').map(Item)}
  </main>
}

function Customers() {
  const [query, setQuery] = useState(''), [results, setResults] = useState([]), [selected, setSelected] = useState(null), [notes, setNotes] = useState(''), [message, setMessage] = useState(''), [busy, setBusy] = useState(false)
  const search = async value => {
    setBusy(true); setMessage(''); setSelected(null); setNotes(''); setResults([])
    try { setResults(await api('/admin/customers?q=' + encodeURIComponent(value))); }
    catch (e) { setMessage(e.message) }
    setBusy(false)
  }
  useEffect(() => { search('') }, [])
  const open = async customer => {
    setBusy(true); setMessage('')
    try { const profile = await api('/admin/customers/' + customer.id); setSelected(profile); setNotes(profile.notes || '') }
    catch (e) { setMessage(e.message) }
    setBusy(false)
  }
  const save = async () => {
    if (!selected) return
    setBusy(true); setMessage('')
    try { await api(`/admin/customers/${selected.customer.id}/notes`, { method: 'PUT', body: { notes } }); setMessage('Note salvate.') }
    catch (e) { setMessage(e.message) }
    setBusy(false)
  }
  return <main><Brand /><p className="eyebrow">GESTIONE CLIENTI</p><h2>Clienti</h2>
    <form className="row customer-search" onSubmit={e => { e.preventDefault(); search(query) }}><input aria-label="Cerca cliente" placeholder="Nome, telefono o email" value={query} onChange={e => setQuery(e.target.value)} /><button disabled={busy}>Cerca</button></form>
    {message && <p className="mu" role="status">{message}</p>}
    <div className="customer-layout"><section aria-label="Elenco clienti">{results.map(c => <button type="button" className={'card customer-result' + (selected?.customer.id === c.id ? ' on' : '')} key={c.id} onClick={() => open(c)}><b>{c.name}</b><span>{c.phone}</span><span>{c.email || 'Email non inserita'}</span><small>{c.totalVisits} visite · {c.stamps} timbri</small></button>)}{!results.length && <p className="mu">{busy ? 'Caricamento…' : 'Nessuna cliente trovata.'}</p>}</section>
      {selected && <section className="card customer-profile"><div className="row"><h3>{selected.customer.name}</h3><span className="badge">{selected.customer.totalVisits} visite</span></div><a href={'tel:' + selected.customer.phone}>{selected.customer.phone}</a>{selected.customer.email && <a href={'mailto:' + selected.customer.email}>{selected.customer.email}</a>}
        <p className="mu">Tessera: {selected.customer.stamps}/{selected.customer.goal} · omaggi usati: {selected.customer.freeUsed}</p>
        <label htmlFor="customer-notes">Note interne</label><textarea id="customer-notes" maxLength={4000} rows={4} value={notes} onChange={e => setNotes(e.target.value)} placeholder="Preferenze o informazioni utili per il prossimo appuntamento" /><button disabled={busy} onClick={save}>Salva note</button>
        <h3 style={{ marginTop: 22 }}>Storico appuntamenti</h3>{selected.bookings.length ? selected.bookings.map(b => <article className="customer-booking" key={b.id}><b>{when(b.start)}</b><span>{b.service}{b.extras ? ' · ' + b.extras : ''}</span><small>{STATUS[b.status]} · {b.price} €</small></article>) : <p className="mu">Nessun appuntamento registrato.</p>}
      </section>}
    </div>
  </main>
}

export default function App() {
  const [user, setUser] = useState(null), [ready, setReady] = useState(!tk()), [cat, setCat] = useState(null), [store, setStore] = useState(null), [down, setDown] = useState(false), [bootMessage, setBootMessage] = useState(''), [tab, setTab] = useState('book'), [resetToken, setResetToken] = useState(() => {
    const url = new URL(window.location.href), token = url.searchParams.get('reset')
    if (token) { url.searchParams.delete('reset'); window.history.replaceState(null, '', `${url.pathname}${url.search}${url.hash}`) }
    return token
  })
  const install = usePwaInstall()
  const refresh = useCallback(() => api('/me').then(setUser).catch(() => {}), [])
  const loadCatalog = useCallback(async () => {
    setDown(false); setBootMessage('')
    try { setCat(await api('/catalog')); api('/store').then(setStore).catch(() => {}) }
    catch (e) { setDown(true); setBootMessage(e.message) }
  }, [])
  useEffect(() => {
    loadCatalog()
    if (tk()) api('/me').then(setUser).catch(() => localStorage.removeItem('tk')).finally(() => setReady(true))
  }, [loadCatalog])
  if (down) return <main className="auth-main connection-state"><Brand /><span className="eyebrow">CONNESSIONE</span><h2>Non riesco a raggiungere il servizio</h2><p className="mu">Controlla la connessione oppure riprova tra qualche secondo.</p>{bootMessage && <p className="mu">{bootMessage}</p>}<button onClick={loadCatalog}>Riprova</button></main>
  if (!ready || !cat) return <div className="center"><span className="spinner" /><span>Sto preparando Very Nails…</span></div>
  if (resetToken) return <><PasswordReset token={resetToken} onDone={() => { window.history.replaceState(null, '', window.location.pathname); setResetToken(null) }} /><StoreInfo info={store} /></>
  if (!user) return <><Auth install={install} onDone={(t, u) => { localStorage.setItem('tk', t); setUser(u); setTab(u.role === 'ADMIN' ? 'agenda' : 'book') }} /><StoreInfo info={store} /></>
  const admin = user.role === 'ADMIN'
  const tabs = admin ? [['agenda', 'Agenda'], ['customers', 'Clienti'], ['account', 'Account']] : [['book', 'Prenota'], ['mine', 'Prenotazioni'], ['card', 'Fidelity'], ['account', 'Account']]
  const logout = () => { localStorage.removeItem('tk'); setUser(null); setTab('book') }
  return <>
    {tab === 'book' && <Book cat={cat} user={user} done={() => { refresh(); setTab('mine') }} />}
    {tab === 'mine' && <Mine refresh={refresh} store={store} onBook={() => setTab('book')} />}
    {tab === 'card' && <Card user={user} />}
    {tab === 'agenda' && <Agenda />}
    {tab === 'customers' && <Customers />}
    {tab === 'account' && <Account user={user} refresh={refresh} onLogout={logout} install={install} />}
    <StoreInfo info={store} />
    <nav aria-label="Navigazione principale">{tabs.map(([k, l]) => <button key={k} type="button" aria-current={tab === k ? 'page' : undefined} className={tab === k ? 'on' : ''} onClick={() => setTab(k)}><NavIcon name={k} /><span>{l}</span></button>)}</nav>
  </>
}
