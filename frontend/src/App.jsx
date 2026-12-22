import { useCallback, useEffect, useRef, useState } from 'react'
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
const when = s => new Date(s).toLocaleString('it-IT', { timeZone: 'Europe/Rome', weekday: 'long', day: 'numeric', month: 'long', hour: '2-digit', minute: '2-digit' })
const today = () => new Date().toLocaleDateString('sv-SE', { timeZone: 'Europe/Rome' })
const bookingTotals = (service, extras, catalog) => {
  if (!service) return { minutes: 0, price: 0 }
  let minutes = service.minutes, price = service.price, bonus = 0
  for (const extra of catalog) {
    const quantity = extras[extra.id] || 0
    minutes += extra.minutes * quantity; price += extra.price * quantity
    if (extra.id === 'swa') bonus += extra.minutes * quantity
  }
  const cap = service.id.startsWith('ric') ? 120 : service.id.startsWith('rit') ? 80 : 999
  return { minutes: Math.min(minutes - bonus, cap) + bonus, price }
}
function useAvailableSlots(date, minutes, enabled = true) {
  const [slots, setSlots] = useState([]), [loading, setLoading] = useState(false), [error, setError] = useState(''), [revision, setRevision] = useState(0)
  const reload = useCallback(() => setRevision(value => value + 1), [])
  useEffect(() => {
    let active = true
    setSlots([]); setError('')
    if (!enabled || !date || !minutes) { setLoading(false); return () => { active = false } }
    setLoading(true)
    api(`/slots?date=${encodeURIComponent(date)}&minutes=${minutes}`)
      .then(result => { if (active) setSlots(result) })
      .catch(problem => { if (active) setError(problem.message) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [date, minutes, enabled, revision])
  return { slots, loading, error, reload }
}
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
    report: <><path d="M4 19V5M4 19h17" /><path d="m7 15 4-4 3 2 5-6" /><path d="M19 7v4h-4" /></>,
    account: <><circle cx="12" cy="8" r="4" /><path d="M5 21a7 7 0 0 1 14 0" /></>,
    book: <><path d="m12 3 1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8L12 3Z" /><path d="m19 15 .9 2.1L22 18l-2.1.9L19 21l-.9-2.1L16 18l2.1-.9L19 15Z" /></>,
    mine: <><rect x="4" y="4" width="16" height="17" rx="3" /><path d="M8 2v4M16 2v4M4 9h16M8 13h3M8 17h7" /></>,
    card: <><path d="M20 12v8H4v-8M2 7h20v5H2zM12 7v13" /><path d="M12 7H7.5a2.5 2.5 0 1 1 2.3-3.5L12 7Zm0 0h4.5a2.5 2.5 0 1 0-2.3-3.5L12 7Z" /></>,
  }
  return <svg className="nav-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{paths[name]}</svg>
}

function usePwaInstall() {
  const isStandalone = () => window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true
  const [prompt, setPrompt] = useState(null), [installed, setInstalled] = useState(isStandalone), [waitingWorker, setWaitingWorker] = useState(null)
  useEffect(() => {
    const available = event => { event.preventDefault(); setPrompt(event) }
    const completed = () => { setInstalled(true); setPrompt(null) }
    const controllerChanged = () => {
      if (sessionStorage.getItem('very-nails-reload-after-update') === '1') {
        sessionStorage.removeItem('very-nails-reload-after-update')
        window.location.reload()
      }
    }
    window.addEventListener('beforeinstallprompt', available)
    window.addEventListener('appinstalled', completed)
    navigator.serviceWorker?.addEventListener('controllerchange', controllerChanged)
    if (import.meta.env.PROD && 'serviceWorker' in navigator) {
      navigator.serviceWorker.register('/sw.js').then(registration => {
        const checkWaiting = () => { if (registration.waiting && navigator.serviceWorker.controller) setWaitingWorker(registration.waiting) }
        checkWaiting()
        registration.addEventListener('updatefound', () => {
          const installing = registration.installing
          installing?.addEventListener('statechange', () => {
            if (installing.state === 'installed' && navigator.serviceWorker.controller) checkWaiting()
          })
        })
        document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'visible' && navigator.onLine) registration.update().catch(() => {}) })
      }).catch(() => {})
    }
    return () => { window.removeEventListener('beforeinstallprompt', available); window.removeEventListener('appinstalled', completed); navigator.serviceWorker?.removeEventListener('controllerchange', controllerChanged) }
  }, [])
  return {
    prompt, installed, waitingWorker,
    clearPrompt: () => setPrompt(null),
    dismissUpdate: () => setWaitingWorker(null),
    activateUpdate: () => { sessionStorage.setItem('very-nails-reload-after-update', '1'); waitingWorker?.postMessage({ type: 'SKIP_WAITING' }) },
  }
}

function PwaUpdateNotice({ install }) {
  if (!install.waitingWorker) return null
  return <aside className="pwa-update" role="status"><span><b>Very Nails si è aggiornata</b><small>Ricarica per usare la versione più recente.</small></span><button type="button" onClick={install.activateUpdate}>Aggiorna</button><button type="button" className="pwa-dismiss" aria-label="Più tardi" onClick={install.dismissUpdate}>×</button></aside>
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
  const [reg, setReg] = useState(false), [forgot, setForgot] = useState(false), [awaitingVerification, setAwaitingVerification] = useState(false), [f, setF] = useState({ name: '', phone: '', identifier: '', email: '', password: '' }), [err, setErr] = useState(''), [notice, setNotice] = useState(''), [busy, setBusy] = useState(false)
  const set = k => e => setF({ ...f, [k]: e.target.value })
  const go = async () => {
    setBusy(true); setErr(''); setNotice('')
    try {
      if (forgot) { await api('/auth/password/forgot', { method: 'POST', body: { email: f.email } }); setNotice('Se l’indirizzo è associato a un account, riceverai un link per reimpostare la password.'); }
      else {
        const d = await api(reg ? '/auth/register' : '/auth/login', { method: 'POST', body: reg ? f : { identifier: f.identifier.trim(), password: f.password } })
        if (d.verificationRequired) {
          setAwaitingVerification(true)
          setNotice(d.emailSent ? 'Account creato. Controlla la tua email e apri il link di verifica prima di accedere.' : 'Account creato, ma l’email non è partita. Controlla la configurazione email del negozio o chiedi un nuovo link più tardi.')
          setBusy(false)
          return
        }
        const { token, user } = parseAuthResponse(d)
        onDone(token, user)
      }
    }
    catch (e) { setErr(e.message) }
    setBusy(false)
  }
  const resendVerification = async () => {
    setBusy(true); setErr('')
    try { await api('/auth/email/resend', { method: 'POST', body: { email: f.email } }); setNotice('Se l’account richiede la verifica, riceverai un nuovo link via email.') }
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
    {!awaitingVerification && <button type="button" style={{ width: '100%', marginTop: 8 }} disabled={busy} onClick={go}>{busy ? 'Attendi…' : forgot ? 'Invia link di recupero' : reg ? 'Crea account' : 'Accedi'}</button>}
    {awaitingVerification && <button type="button" className="o" style={{ width: '100%', marginTop: 8 }} disabled={busy} onClick={resendVerification}>{busy ? 'Attendi…' : 'Invia di nuovo il link'}</button>}
    {!reg && !forgot && <p className="mu" style={{ textAlign: 'center' }}><a href="#" onClick={e => { e.preventDefault(); setForgot(true); setErr(''); setNotice('') }}>Password dimenticata?</a></p>}
    <p className="mu" style={{ textAlign: 'center' }}>
      {forgot ? 'Ti ricordi la password?' : reg ? 'Hai già un account?' : 'Prima volta qui?'}{' '}
      <a href="#" onClick={e => { e.preventDefault(); setForgot(false); setReg(forgot ? false : !reg); setAwaitingVerification(false); setErr(''); setNotice('') }}>{forgot || reg ? 'Accedi' : 'Registrati'}</a>
    </p>
    <InstallApp install={install} />
  </main>
}

function EmailVerify({ token, onDone }) {
  const [state, setState] = useState('loading'), [message, setMessage] = useState('')
  useEffect(() => {
    api('/auth/email/verify', { method: 'POST', body: { token } })
      .then(() => { setState('success'); setMessage('Email verificata. Ora puoi accedere al tuo account.') })
      .catch(error => { setState('error'); setMessage(error.message) })
  }, [token])
  return <main className="auth-main"><Brand /><h2>{state === 'loading' ? 'Verifica email' : state === 'success' ? 'Email verificata' : 'Link non valido'}</h2><p className="mu" role="status">{state === 'loading' ? 'Controllo il link…' : message}</p>{state !== 'loading' && <button style={{ width: '100%' }} onClick={onDone}>Vai all’accesso</button>}</main>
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
  const [sid, setSid] = useState(null), [step, setStep] = useState(1), [ex, setEx] = useState({}), [date, setDate] = useState(today()), [slot, setSlot] = useState(null), [err, setErr] = useState(''), [busy, setBusy] = useState(false)
  const svc = cat.services.find(s => s.id === sid)
  const { minutes: m, price: p } = bookingTotals(svc, ex, cat.extras)
  const { slots, loading: slotsBusy, error: slotsError, reload: load } = useAvailableSlots(date, m, step === 3 && !!svc)
  const free = svc && canUseFreeTreatment(user), total = free ? p - svc.price : p
  useEffect(() => { setSlot(null) }, [sid, date, m])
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
        <span><b>{x.name}</b><br /><span className="mu">{[x.note, x.price ? '+' + eur(x.price) : 'Omaggio', '+' + x.minutes + ' min'].filter(Boolean).join(' · ')}</span></span>
        {x.maxQty === 1 ? <button type="button" aria-pressed={!!ex[x.id]} className={ex[x.id] ? '' : 'o'} onClick={() => bump(x, ex[x.id] ? -1 : 1)}>{ex[x.id] ? 'Aggiunto ✓' : 'Aggiungi'} </button>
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
  const [list, setList] = useState(null), [error, setError] = useState(''), [rescheduling, setRescheduling] = useState(null), [changeNotice, setChangeNotice] = useState('')
  const load = () => { setError(''); api('/bookings/mine').then(setList).catch(e => setError(e.message)) }
  useEffect(() => { load() }, [])
  const cancel = async id => { if (confirm('Annullare la prenotazione?')) { try { await api('/bookings/' + id, { method: 'DELETE' }); load(); refresh() } catch (e) { setError(e.message) } } }
  const upcoming = list?.filter(b => ['PENDING', 'BOOKED'].includes(b.status) && new Date(b.start) >= new Date()).sort((a, b) => new Date(a.start) - new Date(b.start))[0]
  return <main><Brand /><p className="eyebrow">IL TUO SPAZIO</p><h2>Le mie prenotazioni</h2>
    {changeNotice && <p className="notice" role="status">{changeNotice}</p>}
    {upcoming && <section className="upcoming"><span className="upcoming-kicker">IL PROSSIMO APPUNTAMENTO</span><h3>{upcoming.service}</h3><p>{when(upcoming.start)}</p><span className="badge">{STATUS[upcoming.status]}</span><div className="row upcoming-actions"><button onClick={() => addToCalendar(upcoming)}>＋ Aggiungi al calendario</button>{(store?.phone || store?.email) && <button className="o" onClick={() => { const phone = store?.phone?.replace(/[^0-9+]/g, ''); const message = encodeURIComponent(`Ciao Veronica, vorrei chiedere di spostare il mio appuntamento del ${when(upcoming.start)} (${upcoming.service}).`); if (phone) window.open(`https://wa.me/${phone.replace(/^\+/, '')}?text=${message}`, '_blank', 'noopener,noreferrer'); else window.location.href = `mailto:${store.email}?subject=${encodeURIComponent('Richiesta spostamento appuntamento')}&body=${message}` }}>Chiedi di spostarlo</button>}</div><p className="mu">Il promemoria viene salvato nel calendario del tuo telefono.</p></section>}
    {error && <div className="inline-error" role="alert"><span>{error}</span><button className="o" onClick={load}>Riprova</button></div>}
    {!list && !error ? <div className="loading-card"><span className="spinner" />Sto caricando le tue prenotazioni…</div> : list && !list.length ? <div className="empty-state"><span className="empty-icon">✦</span><h3>Ancora nessun appuntamento</h3><p className="mu">Quando prenoti, troverai qui tutti i dettagli.</p><button onClick={onBook}>Prenota un trattamento</button></div> : list &&
      list.map(b => <div className="card" key={b.id}>
        <div className="row"><h3>{b.service}</h3><span className="badge">{STATUS[b.status]}</span></div>
        <div>{when(b.start)}</div>{b.extras && <div className="mu">{b.extras}</div>}
        <div className="price">{b.free ? 'Servizio gratis · ' : ''}{eur(b.price)}</div>
        {b.status === 'BOOKED' && <button className="o" style={{ marginTop: 8 }} onClick={() => addToCalendar(b)}>Aggiungi al calendario</button>}
        {b.rescheduleStatus === 'PENDING' && <div className="reschedule-pending"><span>In attesa di conferma</span><small>Proposta: {when(b.requestedStart)}</small><button type="button" className="o" onClick={async () => { try { await api(`/bookings/${b.id}/reschedule`, { method: 'DELETE' }); setChangeNotice('Proposta ritirata.'); load() } catch (e) { setError(e.message) } }}>Ritira proposta</button></div>}
        {b.status === 'BOOKED' && b.rescheduleStatus === 'NONE' && new Date(b.start) > new Date() && <button type="button" className="o" style={{ marginTop: 8 }} onClick={() => { setRescheduling(b); setChangeNotice('') }}>Proponi un nuovo orario</button>}
        {(b.status === 'BOOKED' || b.status === 'PENDING') && <button className="o" style={{ marginTop: 8 }} onClick={() => cancel(b.id)}>Annulla</button>}
        {rescheduling?.id === b.id && <ReschedulePicker booking={b} onCancel={() => setRescheduling(null)} onSubmitted={() => { setRescheduling(null); setChangeNotice('Proposta inviata. L’appuntamento resta confermato al suo orario attuale finché il negozio non risponde.'); load() }} />}
      </div>)}
  </main>
}

function ReschedulePicker({ booking, onCancel, onSubmitted }) {
  const [date, setDate] = useState(today()), [slot, setSlot] = useState(''), [sending, setSending] = useState(false), [submitError, setSubmitError] = useState('')
  const { slots, loading, error, reload: load } = useAvailableSlots(date, booking.minutes)
  useEffect(() => { setSlot(''); setSubmitError('') }, [date, booking.id])
  const submit = async () => {
    if (!slot) return
    setSending(true); setSubmitError('')
    try { await api(`/bookings/${booking.id}/reschedule`, { method: 'POST', body: { start: `${date}T${slot}` } }); onSubmitted() }
    catch (e) { setSubmitError(e.message) }
    setSending(false)
  }
  return <section className="reschedule-picker"><h3>Proponi un altro orario</h3><p className="mu">La proposta non cambia subito l’appuntamento. Il negozio deve confermarla.</p>
    <label htmlFor={`reschedule-date-${booking.id}`}>Nuova data</label><input id={`reschedule-date-${booking.id}`} type="date" min={today()} value={date} onChange={e => setDate(e.target.value)} />
    <div className="slots">{loading ? <p className="mu slots-message">Cerco gli orari…</p> : error ? <div className="slots-message slots-error"><span>{error}</span><button type="button" className="o" onClick={load}>Riprova</button></div> : slots.length ? slots.map(value => <button type="button" key={value} aria-pressed={slot === value} className={slot === value ? 'on' : ''} onClick={() => setSlot(value)}>{value}</button>) : <p className="mu slots-message">Nessun orario libero in questa data. Prova con un altro giorno.</p>}</div>
    {submitError && <div className="inline-error" role="alert">{submitError}</div>}<div className="reschedule-actions"><button type="button" className="o" onClick={onCancel}>Chiudi</button><button type="button" disabled={!slot || sending || loading} onClick={submit}>{sending ? 'Invio…' : 'Invia proposta'}</button></div>
  </section>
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
  const [email, setEmail] = useState(user.email || ''), [oldPw, setOldPw] = useState(''), [newPw, setNewPw] = useState(''), [msg, setMsg] = useState(''), [deleting, setDeleting] = useState(false), [deleteOpen, setDeleteOpen] = useState(false), [deletePassword, setDeletePassword] = useState(''), [exporting, setExporting] = useState(false)
  const saveEmail = async () => { try { const updated = await api('/me/email', { method: 'PUT', body: { email } }); await refresh(); setMsg(updated.emailVerified ? 'Email aggiornata.' : 'Email aggiornata: verifica il nuovo indirizzo dal link che ti abbiamo inviato.') } catch (e) { setMsg(e.message) } }
  const resendVerification = async () => { try { await api('/auth/email/resend', { method: 'POST', body: { email: user.email } }); setMsg('Se l’email richiede verifica, riceverai un nuovo link.') } catch (e) { setMsg(e.message) } }
  const savePassword = async () => { try { const result = await api('/me/password', { method: 'PUT', body: { currentPassword: oldPw, newPassword: newPw } }); if (result.token) localStorage.setItem('tk', result.token); setOldPw(''); setNewPw(''); setMsg('Password aggiornata.') } catch (e) { setMsg(e.message) } }
  const exportData = async () => {
    setExporting(true); setMsg('')
    try {
      const data = await api('/me/export')
      const url = URL.createObjectURL(new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' }))
      const link = document.createElement('a'); link.href = url; link.download = `very-nails-dati-${today()}.json`; document.body.appendChild(link); link.click(); link.remove(); window.setTimeout(() => URL.revokeObjectURL(url), 1000)
      setMsg('La copia dei tuoi dati è stata scaricata.')
    } catch (e) { setMsg(e.message) }
    setExporting(false)
  }
  const deleteAccount = async () => {
    if (!confirm('Vuoi cancellare definitivamente l’account e i dati associati? Questa operazione non si può annullare.')) return
    setDeleting(true); setMsg('')
    try { await api('/me', { method: 'DELETE', body: { currentPassword: deletePassword } }); localStorage.removeItem('tk'); onLogout() }
    catch (e) { setMsg(e.message) }
    setDeleting(false)
  }
  return <main><Brand /><p className="eyebrow">IMPOSTAZIONI PERSONALI</p><h2>Account</h2><div className="card"><b>{user.name}</b><div className="mu">{user.phone}</div>
    <label>Email per le comunicazioni</label><input type="email" value={email} onChange={e => setEmail(e.target.value)} /><button className="o" onClick={saveEmail}>Aggiorna email</button>
    {!user.emailVerified && <div className="inline-error" role="status"><span>Indirizzo email da verificare.</span><button className="o" onClick={resendVerification}>Invia nuovo link</button></div>}
    <h3 style={{ marginTop: 18 }}>Cambia password</h3><input type="password" placeholder="Password attuale" value={oldPw} onChange={e => setOldPw(e.target.value)} />
    <input type="password" placeholder="Nuova password (almeno 10 caratteri)" value={newPw} onChange={e => setNewPw(e.target.value)} /><button onClick={savePassword}>Aggiorna password</button>
    {msg && <p className="mu" role="status">{msg}</p>}</div>
    <section className="card privacy-card"><span className="eyebrow">I TUOI DATI</span><h3>Esporta o cancella</h3><p className="mu">Puoi scaricare una copia del profilo e degli appuntamenti associati.</p><button className="o" disabled={exporting} onClick={exportData}>{exporting ? 'Preparo il file…' : 'Scarica i miei dati'}</button>
      {user.role === 'CLIENT' ? <div className="danger-zone"><button type="button" className="danger-link" onClick={() => { setDeleteOpen(open => !open); setDeletePassword('') }}>{deleteOpen ? 'Chiudi cancellazione account' : 'Cancella il mio account'}</button>
        {deleteOpen && <div className="delete-panel"><p className="mu">Per proteggere il tuo account, inserisci la password. Prima annulla eventuali appuntamenti futuri in attesa o confermati.</p><label htmlFor="delete-password">Password attuale</label><input id="delete-password" type="password" autoComplete="current-password" value={deletePassword} onChange={e => setDeletePassword(e.target.value)} /><button className="danger-button" disabled={!deletePassword || deleting} onClick={deleteAccount}>{deleting ? 'Cancello…' : 'Conferma cancellazione'}</button></div>}
      </div> : <p className="mu admin-delete-note">La cancellazione dell’account amministrativo richiede il supporto del negozio.</p>}
    </section>
    <InstallApp install={install} /><div className="account-actions"><button className="o logout" onClick={onLogout}>Esci dall’account</button></div></main>
}

function StoreInfo({ info }) {
  if (!info) return null
  return <section className="storeinfo"><b>{info.name}</b>{info.address && <div>{info.address}</div>}{info.phone && <div><a href={'tel:' + info.phone}>{info.phone}</a></div>}{info.email && <div><a href={'mailto:' + info.email}>{info.email}</a></div>}
    <div>{info.cancellation}</div>{info.privacy && <a href={info.privacy} target="_blank" rel="noreferrer">Informativa privacy</a>}</section>
}

function AdminAppointmentForm({ cat, customer, initialDate, onCancel, onCreated }) {
  const [query, setQuery] = useState(''), [customers, setCustomers] = useState(customer ? [customer] : []), [chosen, setChosen] = useState(customer || null)
  const [serviceId, setServiceId] = useState(cat.services[0]?.id || ''), [date, setDate] = useState(initialDate || today()), [extras, setExtras] = useState({})
  const [slot, setSlot] = useState(''), [busy, setBusy] = useState(false), [error, setError] = useState(''), [searchError, setSearchError] = useState(''), [searching, setSearching] = useState(false)
  const service = cat.services.find(item => item.id === serviceId), { minutes, price } = bookingTotals(service, extras, cat.extras)
  const { slots, loading: slotsLoading, error: slotsError, reload: reloadSlots } = useAvailableSlots(date, minutes, !!service)
  useEffect(() => {
    if (customer) return
    let active = true
    setSearching(true); setSearchError(''); setCustomers([])
    const timer = window.setTimeout(() => {
      api('/admin/customers?q=' + encodeURIComponent(query)).then(items => { if (active) setCustomers(items) })
        .catch(e => { if (active) setSearchError(e.message) }).finally(() => { if (active) setSearching(false) })
    }, 250)
    return () => { active = false; window.clearTimeout(timer) }
  }, [query, customer])
  useEffect(() => { setSlot('') }, [date, minutes, serviceId])
  const submit = async () => {
    if (!chosen || !serviceId || !slot) return
    setBusy(true); setError('')
    try { await api('/admin/bookings', { method: 'POST', body: { customerId: chosen.id, serviceId, extras, start: `${date}T${slot}` } }); onCreated() }
    catch (e) { setError(e.message) }
    setBusy(false)
  }
  return <section className="admin-booking-form"><div className="row"><div><span className="eyebrow">NUOVO APPUNTAMENTO</span><h3>Inserisci in agenda</h3></div><button type="button" className="o" onClick={onCancel}>Chiudi</button></div>
    {!customer && <><label htmlFor="admin-customer-search">Cerca cliente</label><input id="admin-customer-search" value={query} onChange={e => { setQuery(e.target.value); setChosen(null) }} placeholder="Nome, telefono o email" />
      <div className="admin-customer-options">{searching ? <p className="mu">Cerco le clienti…</p> : searchError ? <p role="alert">{searchError}</p> : customers.length ? customers.map(item => <button type="button" className={chosen?.id === item.id ? 'on' : 'o'} key={item.id} onClick={() => setChosen(item)}>{item.name} · {item.phone}</button>) : <p className="mu">Nessuna cliente trovata.</p>}</div></>}
    {chosen && <p className="notice">Cliente: <b>{chosen.name}</b> · {chosen.phone}</p>}
    <label htmlFor="admin-service">Trattamento</label><select id="admin-service" value={serviceId} onChange={e => setServiceId(e.target.value)}>{cat.services.map(item => <option key={item.id} value={item.id}>{item.name} · {item.minutes} min · {item.price} €</option>)}</select>
    <fieldset className="admin-extras"><legend>Extra</legend>{cat.extras.map(extra => <label className="admin-extra-choice" key={extra.id}><span>{extra.name} · {extra.price ? `${extra.price} €` : 'omaggio'} · +{extra.minutes} min</span>{extra.maxQty === 1 ? <input type="checkbox" checked={!!extras[extra.id]} onChange={e => setExtras(current => ({ ...current, [extra.id]: e.target.checked ? 1 : 0 }))} /> : <select value={extras[extra.id] || 0} onChange={e => setExtras(current => ({ ...current, [extra.id]: Number(e.target.value) }))}>{Array.from({ length: extra.maxQty + 1 }, (_, n) => <option key={n} value={n}>{n}</option>)}</select>}</label>)}</fieldset>
    <p className="mu">Durata {dur(minutes)} · Totale da {eur(price)}</p>
    <label htmlFor="admin-booking-date">Giorno</label><input id="admin-booking-date" type="date" min={today()} value={date} onChange={e => setDate(e.target.value)} />
    <div className="slots">{slotsLoading ? <p className="mu slots-message">Cerco gli orari…</p> : slotsError ? <div className="slots-message slots-error"><span>{slotsError}</span><button type="button" className="o" onClick={reloadSlots}>Riprova</button></div> : slots.length ? slots.map(value => <button type="button" key={value} aria-pressed={slot === value} className={slot === value ? 'on' : 'o'} onClick={() => setSlot(value)}>{value}</button>) : <p className="mu slots-message">Nessun orario libero per questo trattamento.</p>}</div>
    {error && <div className="inline-error" role="alert">{error}</div>}<button type="button" disabled={!chosen || !slot || busy} onClick={submit}>{busy ? 'Salvataggio…' : 'Conferma appuntamento'}</button>
  </section>
}

function Agenda({ cat }) {
  const [date, setDate] = useState(today()), [list, setList] = useState(null), [monthBookings, setMonthBookings] = useState([]), [month, setMonth] = useState(() => new Date(`${today()}T12:00:00`))
  const [pend, setPend] = useState([]), [reschedules, setReschedules] = useState([]), [ed, setEd] = useState(null), [closures, setClosures] = useState([]), [error, setError] = useState(''), [showCreate, setShowCreate] = useState(false), [swapSelection, setSwapSelection] = useState([]), [swapBusy, setSwapBusy] = useState(false)
  const load = () => { setError(''); setList(null); setPend([]); setReschedules([]); setClosures([]); Promise.all([api('/admin/agenda?date=' + date), api('/admin/pending'), api('/admin/closures'), api('/admin/reschedules')]).then(([agenda, pending, closed, changes]) => { setList(agenda); setPend(pending); setClosures(closed); setReschedules(changes) }).catch(e => setError(e.message)) }
  useEffect(() => { load() }, [date])
  const year = month.getFullYear(), monthIndex = month.getMonth(), first = new Date(year, monthIndex, 1, 12), offset = (first.getDay() + 6) % 7
  const count = new Date(year, monthIndex + 1, 0).getDate(), weeks = Math.ceil((offset + count) / 7)
  const gridStart = new Date(year, monthIndex, 1 - offset, 12), gridEnd = new Date(year, monthIndex, weeks * 7 - offset, 12)
  const keyOf = value => `${value.getFullYear()}-${String(value.getMonth() + 1).padStart(2, '0')}-${String(value.getDate()).padStart(2, '0')}`
  useEffect(() => { const from = keyOf(gridStart), to = keyOf(gridEnd); api(`/admin/calendar?from=${from}&to=${to}`).then(setMonthBookings).catch(e => setError(e.message)) }, [year, monthIndex])
  const bookingsByDay = monthBookings.reduce((map, booking) => { const key = booking.start.slice(0, 10); (map[key] ||= []).push(booking); return map }, {})
  const days = Array.from({ length: weeks * 7 }, (_, index) => new Date(year, monthIndex, 1 - offset + index, 12))
  const reloadMonth = () => api(`/admin/calendar?from=${keyOf(gridStart)}&to=${keyOf(gridEnd)}`).then(setMonthBookings).catch(e => setError(e.message))
  const call = async (id, action, body) => { try { await api(`/admin/bookings/${id}/${action}`, { method: 'POST', body: body || {} }); setEd(null) } catch (e) { alert(e.message) } load(); reloadMonth() }
  const decideReschedule = async (id, decision) => { try { await api(`/admin/reschedules/${id}/${decision}`, { method: 'POST' }); load(); reloadMonth() } catch (e) { alert(e.message) } }
  const rej = id => confirm('Rifiutare / annullare?') && api('/bookings/' + id, { method: 'DELETE' }).then(() => { load(); reloadMonth() })
  const isClosed = closures.some(c => c.date === date)
  const toggleClosure = async () => { try { if (isClosed) await api('/admin/closures/' + date, { method: 'DELETE' }); else await api('/admin/closures/' + date, { method: 'PUT', body: { note: prompt('Motivo della chiusura (facoltativo)') || 'Chiusura' } }); load() } catch (e) { alert(e.message) } }
  const toggleSwap = booking => setSwapSelection(current => current.some(item => item.id === booking.id) ? current.filter(item => item.id !== booking.id) : current.length < 2 ? [...current, booking] : [current[1], booking])
  const swap = async () => { if (swapSelection.length !== 2) return; setSwapBusy(true); try { await api('/admin/bookings/swap', { method: 'POST', body: { firstId: swapSelection[0].id, secondId: swapSelection[1].id } }); setSwapSelection([]); load(); reloadMonth() } catch (e) { alert(e.message) } setSwapBusy(false) }
  const Item = b => <div className="card" key={b.id}>
    <div className="row"><h3>{b.start.slice(11, 16)}–{b.end.slice(11, 16)} · {b.customer}</h3><span className="badge">{STATUS[b.status]}</span></div>
    <div className="mu">{new Date(b.start).toLocaleDateString('it-IT', { weekday: 'long', day: 'numeric', month: 'long' })} · {dur(b.minutes)}</div><div>{b.service}{b.extras ? ' + ' + b.extras : ''}</div>
    <div className="mu"><a href={'tel:' + b.phone} style={{ color: 'inherit' }}>{b.phone}</a> · {b.free ? 'GRATIS (fidelity) + extra ' : ''}{eur(b.price)}</div>
    {ed?.id === b.id ? <div style={{ marginTop: 8 }}><div className="row"><input type="date" value={ed.date} onChange={e => setEd({ ...ed, date: e.target.value })} /><select value={ed.time} onChange={e => setEd({ ...ed, time: e.target.value })}>{['09:00','11:00','14:00','16:00','18:00'].map(time => <option key={time}>{time}</option>)}</select></div><div className="row"><span className="mu">Durata (minuti)</span><input type="number" min="5" step="5" style={{ width: 100 }} value={ed.minutes} onChange={e => setEd({ ...ed, minutes: e.target.value })} /></div><div className="row" style={{ justifyContent: 'flex-start', marginTop: 6 }}><button onClick={() => call(b.id, 'confirm', { start: `${ed.date}T${ed.time}`, minutes: Number(ed.minutes) })}>Salva e conferma</button><button className="o" onClick={() => setEd(null)}>Chiudi</button></div></div> : (b.status === 'PENDING' || b.status === 'BOOKED') && <div className="row appointment-actions" style={{ marginTop: 8, justifyContent: 'flex-start', flexWrap: 'wrap' }}>
      {b.status === 'PENDING' ? <button onClick={() => call(b.id, 'confirm')}>✓ Conferma</button> : <button onClick={() => call(b.id, 'done')}>✓ Fatto</button>}
      <button className="o" onClick={() => setEd({ id: b.id, date: b.start.slice(0, 10), time: b.start.slice(11, 16), minutes: b.minutes })}>Modifica</button>
      {b.status === 'BOOKED' && new Date(b.start) > new Date() && <button className={swapSelection.some(item => item.id === b.id) ? '' : 'o'} onClick={() => toggleSwap(b)}>{swapSelection.some(item => item.id === b.id) ? '✓ Selezionato per scambio' : 'Scambia orario'}</button>}
      {b.status === 'BOOKED' && <button className="o" onClick={() => call(b.id, 'noshow')}>Non venuta</button>}<button className="o" onClick={() => rej(b.id)}>{b.status === 'PENDING' ? 'Rifiuta' : 'Annulla'}</button></div>}
  </div>
  return <main className="admin-agenda"><Brand />
    {error && <div className="inline-error" role="alert"><span>{error}</span><button className="o" onClick={load}>Ricarica</button></div>}
    {reschedules.length > 0 && <section className="reschedule-admin"><span className="eyebrow">DA VALUTARE · {reschedules.length}</span><h2>Richieste di spostamento</h2>{reschedules.map(request => <article className="card reschedule-request" key={request.id}><div className="row"><h3>{request.customer} · {request.service}</h3><span className="badge">Proposta</span></div><p><b>Attuale:</b> {when(request.currentStart)}</p><p><b>Richiesto:</b> {when(request.requestedStart)}</p>{request.phone && <a href={'tel:' + request.phone}>Contatta {request.customer}</a>}<div className="reschedule-actions"><button onClick={() => decideReschedule(request.id, 'accept')}>Conferma nuovo orario</button><button className="o" onClick={() => decideReschedule(request.id, 'reject')}>Rifiuta proposta</button></div></article>)}</section>}
    {pend.length > 0 && <><h2>Da confermare ({pend.length})</h2>{pend.map(Item)}</>}
    <div className="agenda-heading"><div><span className="eyebrow">PIANIFICAZIONE</span><h2>Calendario appuntamenti</h2></div><button onClick={() => setShowCreate(value => !value)}>{showCreate ? 'Chiudi' : '+ Nuovo appuntamento'}</button></div>
    {showCreate && <AdminAppointmentForm cat={cat} initialDate={date} onCancel={() => setShowCreate(false)} onCreated={() => { setShowCreate(false); load(); reloadMonth() }} />}
    <section className="month-calendar" aria-label="Calendario mensile"><div className="month-calendar-head"><button className="o" aria-label="Mese precedente" onClick={() => setMonth(new Date(year, monthIndex - 1, 1, 12))}>‹</button><h3>{month.toLocaleDateString('it-IT', { month: 'long', year: 'numeric' })}</h3><button className="o" aria-label="Mese successivo" onClick={() => setMonth(new Date(year, monthIndex + 1, 1, 12))}>›</button><button className="o" onClick={() => { setMonth(new Date(`${today()}T12:00:00`)); setDate(today()) }}>Oggi</button></div>
      <div className="calendar-grid calendar-weekdays">{['Lun','Mar','Mer','Gio','Ven','Sab','Dom'].map(day => <span key={day}>{day}</span>)}</div><div className="calendar-grid">{days.map(day => { const key = keyOf(day), appointments = bookingsByDay[key] || []; return <button type="button" key={key} className={`calendar-day${day.getMonth() !== monthIndex ? ' outside' : ''}${date === key ? ' selected' : ''}${[0,6].includes((day.getDay()+6)%7) ? ' weekend' : ''}`} onClick={() => setDate(key)} aria-label={`${day.toLocaleDateString('it-IT')} · ${appointments.length} appuntamenti`}><span className="calendar-day-number">{day.getDate()}</span>{appointments.slice(0, 2).map(item => <span className={`calendar-event ${item.status.toLowerCase()}`} key={item.id}><b>{item.start.slice(11,16)}</b> {item.customer.split(' ')[0]}</span>)}{appointments.length > 2 && <small className="calendar-more">+{appointments.length - 2} altri</small>}</button> })}</div></section>
    <div className="agenda-day-heading"><div><span className="eyebrow">APPUNTAMENTI DEL</span><h2>{new Date(`${date}T12:00:00`).toLocaleDateString('it-IT', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })}</h2></div><input aria-label="Scegli giorno" type="date" value={date} onChange={e => setDate(e.target.value)} /></div>
    {swapSelection.length > 0 && <section className="swap-panel"><div><b>Scambio appuntamenti</b><p className="mu">Seleziona due clienti, anche in giorni diversi. Gli orari verranno invertiti insieme.</p>{swapSelection.map(item => <span className="swap-chip" key={item.id}>{item.customer} · {when(item.start)}</span>)}</div><div className="row"><button disabled={swapSelection.length !== 2 || swapBusy} onClick={swap}>{swapBusy ? 'Scambio…' : 'Scambia i due orari'}</button><button className="o" onClick={() => setSwapSelection([])}>Annulla</button></div></section>}
    <button className="o closure-toggle" onClick={toggleClosure}>{isClosed ? 'Riapri questa giornata' : 'Segna come giornata di chiusura'}</button>{isClosed && <div className="sum">Giornata chiusa · {closures.find(c => c.date === date)?.note}</div>}
    {!list && !error ? <div className="loading-card"><span className="spinner" />Carico l’agenda…</div> : list && !list.filter(b => b.status !== 'PENDING').length ? <div className="empty-state compact-empty"><h3>Giornata libera</h3><p className="mu">Non ci sono appuntamenti per questa data.</p></div> : list?.filter(b => b.status !== 'PENDING').map(Item)}
  </main>
}

function Report() {
  const [from, setFrom] = useState(`${today().slice(0, 7)}-01`), [to, setTo] = useState(today()), [data, setData] = useState(null), [loading, setLoading] = useState(true), [error, setError] = useState('')
  const load = useCallback(() => {
    setLoading(true); setData(null); setError('')
    api(`/admin/reports?from=${from}&to=${to}`).then(setData).catch(e => setError(e.message)).finally(() => setLoading(false))
  }, [from, to])
  useEffect(() => { load() }, [load])
  const currency = amount => new Intl.NumberFormat('it-IT', { style: 'currency', currency: 'EUR', maximumFractionDigits: 0 }).format(amount || 0)
  const maxAppointments = Math.max(1, ...(data?.services || []).map(service => service.appointments))
  return <main><Brand /><p className="eyebrow">RIEPILOGO ATTIVITÀ</p><h2>Report</h2><p className="mu">Consulta appuntamenti e incassi registrati nel periodo scelto.</p>
    <section className="report-filters"><div><label htmlFor="report-from">Dal</label><input id="report-from" type="date" value={from} max={to} onChange={e => setFrom(e.target.value)} /></div><div><label htmlFor="report-to">Al</label><input id="report-to" type="date" value={to} min={from} onChange={e => setTo(e.target.value)} /></div></section>
    {error && <div className="inline-error" role="alert"><span>{error}</span><button className="o" onClick={load}>Riprova</button></div>}
    {loading ? <div className="loading-card"><span className="spinner" />Preparo il riepilogo…</div> : data && <>
      <div className="report-metrics"><article className="report-metric report-revenue"><span>Incassi registrati</span><strong>{currency(data.revenue)}</strong><small>da {data.completed} trattamenti completati</small></article><article className="report-metric"><span>Appuntamenti totali</span><strong>{data.total}</strong><small>nel periodo selezionato</small></article><article className="report-metric"><span>Confermati</span><strong>{data.confirmed}</strong><small>in agenda</small></article><article className="report-metric"><span>Media per completato</span><strong>{currency(data.averageTicket)}</strong><small>importo medio registrato</small></article></div>
      <section className="card report-breakdown"><h3>Stato appuntamenti</h3><div className="report-status"><span>In attesa</span><b>{data.pending}</b></div><div className="report-status"><span>Completati</span><b>{data.completed}</b></div><div className="report-status"><span>Annullati</span><b>{data.cancelled}</b></div><div className="report-status"><span>Non presentati</span><b>{data.noShow}</b></div><div className="report-status"><span>Trattamenti omaggio</span><b>{data.free}</b></div></section>
      <section className="card report-breakdown"><h3>Trattamenti</h3>{data.services.length ? data.services.map(service => <div className="service-report" key={service.service}><div className="row"><b>{service.service}</b><span>{service.appointments} · {currency(service.revenue)}</span></div><div className="service-bar"><span style={{ width: `${Math.max(4, service.appointments / maxAppointments * 100)}%` }} /></div></div>) : <p className="mu">Nessun appuntamento nel periodo selezionato.</p>}</section>
      <p className="mu report-note">Gli incassi sono la somma degli importi salvati per i trattamenti completati; questo riepilogo è gestionale e non sostituisce la contabilità.</p>
    </>}
  </main>
}

function Customers({ cat }) {
  const [query, setQuery] = useState(''), [results, setResults] = useState([]), [selected, setSelected] = useState(null), [notes, setNotes] = useState(''), [message, setMessage] = useState(''), [busy, setBusy] = useState(false)
  const [creating, setCreating] = useState(false)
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
        <button type="button" onClick={() => setCreating(value => !value)}>{creating ? 'Chiudi' : '+ Prenota per questa cliente'}</button>
        {creating && <AdminAppointmentForm cat={cat} customer={selected.customer} initialDate={today()} onCancel={() => setCreating(false)} onCreated={() => { setCreating(false); setMessage('Appuntamento inserito e confermato.'); open(results.find(item => item.id === selected.customer.id) || selected.customer) }} />}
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
  }), [verificationToken, setVerificationToken] = useState(() => {
    const url = new URL(window.location.href), token = url.searchParams.get('verify')
    if (token) { url.searchParams.delete('verify'); window.history.replaceState(null, '', `${url.pathname}${url.search}${url.hash}`) }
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
  if (down) return <><PwaUpdateNotice install={install} /><main className="auth-main connection-state"><Brand /><span className="eyebrow">CONNESSIONE</span><h2>Non riesco a raggiungere il servizio</h2><p className="mu">Controlla la connessione oppure riprova tra qualche secondo.</p>{bootMessage && <p className="mu">{bootMessage}</p>}<button onClick={loadCatalog}>Riprova</button></main></>
  if (!ready || !cat) return <div className="center"><span className="spinner" /><span>Sto preparando Very Nails…</span></div>
  if (resetToken) return <><PwaUpdateNotice install={install} /><PasswordReset token={resetToken} onDone={() => { window.history.replaceState(null, '', window.location.pathname); setResetToken(null) }} /><StoreInfo info={store} /></>
  if (verificationToken) return <><PwaUpdateNotice install={install} /><EmailVerify token={verificationToken} onDone={() => { window.history.replaceState(null, '', window.location.pathname); setVerificationToken(null) }} /><StoreInfo info={store} /></>
  if (!user) return <><PwaUpdateNotice install={install} /><Auth install={install} onDone={(t, u) => { localStorage.setItem('tk', t); setUser(u); setTab(u.role === 'ADMIN' ? 'agenda' : 'book') }} /><StoreInfo info={store} /></>
  const admin = user.role === 'ADMIN'
  const tabs = admin ? [['agenda', 'Agenda'], ['customers', 'Clienti'], ['report', 'Report'], ['account', 'Account']] : [['book', 'Prenota'], ['mine', 'Prenotazioni'], ['card', 'Fidelity'], ['account', 'Account']]
  const logout = async () => {
    try { await api('/session/logout', { method: 'POST' }) } catch { /* local logout must work offline too */ }
    localStorage.removeItem('tk'); setUser(null); setTab('book')
  }
  return <>
    <PwaUpdateNotice install={install} />
    {tab === 'book' && <Book cat={cat} user={user} done={() => { refresh(); setTab('mine') }} />}
    {tab === 'mine' && <Mine refresh={refresh} store={store} onBook={() => setTab('book')} />}
    {tab === 'card' && <Card user={user} />}
    {tab === 'agenda' && <Agenda cat={cat} />}
    {tab === 'customers' && <Customers cat={cat} />}
    {tab === 'report' && <Report />}
    {tab === 'account' && <Account user={user} refresh={refresh} onLogout={logout} install={install} />}
    <StoreInfo info={store} />
    <nav aria-label="Navigazione principale">{tabs.map(([k, l]) => <button key={k} type="button" aria-current={tab === k ? 'page' : undefined} className={tab === k ? 'on' : ''} onClick={() => setTab(k)}><NavIcon name={k} /><span>{l}</span></button>)}</nav>
  </>
}
