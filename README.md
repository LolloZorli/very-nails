# Very Nails

Applicazione web installabile per gestire prenotazioni, agenda e fidelity card di Very Nails by Veronica Montorselli. L’interfaccia è pensata prima per smartphone iOS e Android e si adatta anche a tablet e computer.

## Cosa può fare

### Clienti

- Creare un account con nome, telefono, email e password.
- Verificare l’email prima del primo accesso; chiedere un nuovo link dalla schermata di accesso o dall’account.
- Accedere usando il **telefono oppure l’email** associata all’account e la password.
- Consultare servizi, prezzi, durata e aggiunte disponibili.
- Inviare una richiesta scegliendo giorno e orario disponibili.
- Scegliere tra gli orari disponibili delle 9:00, 11:00, 14:00, 16:00 e 18:00; aggiungere Swarovski come omaggio con 5 minuti aggiuntivi.
- Vedere lo stato delle proprie prenotazioni e annullare una richiesta o un appuntamento confermato.
- Proporre un nuovo orario per un appuntamento confermato e ritirare la proposta finché è in attesa.
- Aggiungere al calendario del telefono un appuntamento confermato, con promemoria il giorno prima.
- Consultare la fidelity card e cambiare email o password.
- Richiedere il reset password tramite email.
- Scaricare un’esportazione JSON del profilo, degli appuntamenti e delle note associate; richiedere la cancellazione dell’account.
- Ricevere un promemoria email automatico circa 24 ore prima di un appuntamento confermato (se il servizio email è configurato).

### Negozio

- Accedere all’agenda amministrativa con telefono o email e password.
- Confermare, modificare, completare o annullare le richieste.
- Consultare gli appuntamenti in calendario mensile, creare appuntamenti confermati dalla scheda cliente o direttamente dall’agenda e scambiare gli orari di due clienti anche tra giornate diverse.
- Segnare un appuntamento come non presentato.
- Chiudere e riaprire una giornata.
- Aggiornare email e password dell’account.
- Cercare clienti per nome, telefono o email, consultare lo storico e salvare note interne riservate al negozio.
- Valutare le proposte di spostamento e consultare report per periodo su appuntamenti, trattamenti completati e importi registrati.

Le prenotazioni inviate dalle clienti sono richieste: diventano confermate dopo l’azione del negozio in Agenda. Una proposta di spostamento non cambia l’orario già confermato finché il negozio non l’accetta. La cancellazione dell’account cliente richiede la password e l’annullamento degli appuntamenti futuri in attesa o confermati; gli appuntamenti passati restano nei dati gestionali senza il collegamento al profilo cancellato. L’app richiede una connessione internet per prenotazioni e agenda.

Gli appuntamenti partono dagli orari fissi delle 9:00, 11:00, 14:00, 16:00 e 18:00 dal lunedì al venerdì. L’orario viene proposto solo se la durata del trattamento entra nella fascia di lavoro e non si sovrappone ad altri appuntamenti. Swarovski è selezionabile come extra gratuito e aggiunge 5 minuti per quantità.

## Tecnologie

- Frontend: React 19 e Vite 8.
- Backend: Java 21 e Spring Boot 4.2.
- Database: PostgreSQL su Neon, con migrazioni Flyway.
- Deploy: Render Static Site per il frontend e Docker Web Service per il backend.
- CI e scansioni: GitHub Actions, Maven, npm, Gitleaks e Trivy.

## Sviluppo locale

Occorrono Node.js 22, npm, Java 21, Maven e accesso a un database PostgreSQL.

1. Avvia il backend da `vn/backend` con queste variabili d’ambiente:

   - `DB_URL`, `DB_USER`, `DB_PASSWORD`
   - `ADMIN_PHONE`, `ADMIN_PASSWORD` (almeno 10 caratteri)
   - `APP_SECRET` (almeno 32 caratteri casuali)
   - `FRONTEND_URL=http://localhost:5173`

2. Esegui `mvn spring-boot:run` nella cartella `backend`. Il backend ascolta sulla porta 8080, salvo diversa variabile `PORT`.
3. In un altro terminale entra in `frontend`, esegui `npm ci` e poi `npm run dev`.
4. Apri `http://localhost:5173`. Vite inoltra `/api` al backend locale.

Per provare l’invio email in locale, configura anche `MAIL_FROM` e `BREVO_API_KEY` oppure le variabili SMTP descritte più avanti.

## Pubblicazione su Render e Neon

Il file `render.yaml` definisce i servizi Render. Per configurarli:

1. Crea un database PostgreSQL su Neon. Copia URL, nome utente e password. Se Neon fornisce `postgresql://UTENTE:PASSWORD@HOST/NOME?sslmode=require`, usa:

   - `DB_URL`: `jdbc:postgresql://HOST/NOME?sslmode=require`
   - `DB_USER`: `UTENTE`
   - `DB_PASSWORD`: `PASSWORD`

2. Su Render scegli **New → Blueprint**, collega il repository e usa il branch `master`.
3. Inserisci sul servizio `very-nails-be` le variabili elencate nella tabella qui sotto. `APP_SECRET` è generata dal Blueprint.
4. Inserisci l’origine HTTPS assegnata al sito `very-nails-fe` in `FRONTEND_URL`, senza percorso né slash finale. Se il dominio frontend non è ancora disponibile durante la prima configurazione, aggiorna la variabile appena Render assegna l’URL e ridistribuisci il backend.
5. Attendi che i controlli GitHub passino e che Render completi entrambi i deploy.

### Variabili del backend

| Variabile | Necessità | Uso |
|---|---|---|
| `DB_URL` | Obbligatoria | URL JDBC di Neon |
| `DB_USER` | Obbligatoria | Utente PostgreSQL |
| `DB_PASSWORD` | Obbligatoria | Password PostgreSQL |
| `ADMIN_PHONE` | Obbligatoria | Numero iniziale dell’account amministrativo |
| `ADMIN_PASSWORD` | Obbligatoria | Password iniziale, almeno 10 caratteri |
| `ADMIN_PASSWORD_VERSION` | Facoltativa | Per ruotare la password admin da Render, imposta un valore nuovo (per esempio `2026-12`). La rotazione incrementa la versione di autenticazione e revoca i token esistenti. Cambiare solo `ADMIN_PASSWORD` non sovrascrive una password aggiornata dall’app. |
| `ADMIN_EMAIL` | Raccomandata | Email iniziale dell’admin e destinatario delle nuove richieste |
| `APP_SECRET` | Obbligatoria | Segreto HMAC; generato dal Blueprint |
| `FRONTEND_URL` | Obbligatoria | Origine HTTPS frontend, usata per CORS e link di reset |
| `BREVO_API_KEY` | Per email su Render Free | Chiave API Brevo, non la chiave SMTP |
| `MAIL_FROM` | Per email | Indirizzo mittente verificato su Brevo |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | Solo SMTP | Credenziali SMTP; su Render Free le porte 25, 465 e 587 in uscita sono bloccate |
| `STORE_NAME`, `STORE_ADDRESS`, `STORE_PHONE`, `STORE_EMAIL` | Facoltative | Dati pubblici del negozio |
| `CANCELLATION_POLICY`, `PRIVACY_URL` | Facoltative | Politica di cancellazione e link informativa privacy |

Per Render Free è previsto l’invio tramite `BREVO_API_KEY`, che usa l’API HTTPS di Brevo. Se questa variabile è impostata, l’app usa l’API; altrimenti tenta SMTP se configurato. La chiave Brevo si crea da **Settings → SMTP & API → API keys**. Salvala soltanto nei segreti/variabili Render e non nel repository.

`VITE_API_BASE_URL` sul servizio frontend è collegata nel Blueprint a `RENDER_EXTERNAL_URL` del backend. Non richiede una copia manuale.

### Creazione e accesso admin

Al primo avvio, il backend crea o promuove l’account corrispondente a `ADMIN_PHONE`. Usa `ADMIN_PHONE` e `ADMIN_PASSWORD` per il primo accesso; puoi poi entrare con telefono o email. La password e l’email impostate su Render sono iniziali: i successivi cambi dall’app restano salvati dopo un riavvio. Per cambiare l’email admin, usa la scheda Account.

Le nuove clienti devono registrarsi con telefono ed email. Devono verificare l’indirizzo dal link inviato prima del primo accesso; se l’email non arriva, possono chiedere un nuovo link. Per gli accessi successivi si può usare uno dei due identificativi. Il reset password invia il link all’email verificata dell’account.

## Database e migrazioni

Flyway applica automaticamente le migrazioni in `backend/src/main/resources/db/migration`. Le migrazioni già applicate non vanno modificate o cancellate; per cambiare lo schema si aggiunge una nuova migrazione `Vn__descrizione.sql`. Hibernate controlla lo schema con `ddl-auto=validate` senza modificarlo autonomamente. Non cancellare `flyway_schema_history`.

La migrazione V5 aggiunge note amministrative, stato dei promemoria e contatori persistenti per limitare i tentativi di autenticazione. La migrazione V6 aggiunge le proposte di spostamento; V7 aggiunge verifica email e versione di rotazione della password admin. Il backend applica limiti condivisi tramite PostgreSQL: login (10 per identificativo e 60 per IP ogni 15 minuti), registrazioni (5 per telefono e 20 per IP ogni ora), reset richiesti (3 per email e 10 per IP ogni 30 minuti), reset token (8 per token e 40 per IP ogni ora), verifica e reinvio email. Per l’IP usa gli header inoltrati da Render (preferendo `CF-Connecting-IP` e `True-Client-IP`).

Le operazioni personali richiedono `@PreAuthorize("isAuthenticated()")`; quelle del negozio richiedono `@PreAuthorize("hasRole('ADMIN')")`, oltre alla verifica del token firmato eseguita dal backend. I token durano 12 ore; la migrazione V7 revoca i token più vecchi e chiederà a tutti di accedere di nuovo una sola volta. Uscire dall’account li revoca anche lato server per tutti i dispositivi. Il frontend li conserva in `localStorage`, quindi una vulnerabilità XSS resterebbe un rischio: per passare a cookie `HttpOnly` serve prima configurare frontend e API sotto domini compatibili e adeguare CORS e protezione CSRF.

I promemoria automatici vengono controllati ogni 15 minuti e inviati nell’intervallo tra 23 e 24 ore prima dell’appuntamento confermato. Configura `BREVO_API_KEY` e `MAIL_FROM` oppure SMTP. Sul piano gratuito Render il processo può sospendersi quando inattivo: il controllo pianificato potrebbe quindi slittare o non partire all’ora prevista. Per puntualità garantita serve un servizio sempre attivo o uno scheduler esterno.

## PWA su iPhone e Android

- Dalla schermata di accesso o da **Account**, tocca **Installa** o **Istruzioni** per i passaggi adatti al dispositivo.
- Android: apri il sito HTTPS in Chrome e scegli **Installa app** dal menu.
- iPhone/iPad: apri il sito HTTPS in Safari, tocca **Condividi → Aggiungi alla schermata Home**.

L’app si apre con la propria icona e usa le aree sicure dello schermo. Il service worker conserva la schermata e le risorse statiche; login, prenotazioni e agenda richiedono internet. Le richieste API e i dati personali non vengono memorizzati offline. Quando è pronta una nuova versione, appare un avviso: l’app si aggiorna solo quando tocchi **Aggiorna**.

## CI e deploy

GitHub Actions esegue i controlli sulle push e pull request verso `collaudo` e `master`:

- Backend: `mvn -B verify` con Java 21.
- Frontend: `npm ci`, `npm test` e `npm run build` con Node 22.
- Build dell’immagine Docker backend.
- Scansione segreti Gitleaks e scansione filesystem Trivy; Trivy blocca la CI per vulnerabilità HIGH/CRITICAL con fix disponibili.

`collaudo` esegue i controlli ma non pubblica servizi. Render osserva `master` e distribuisce frontend e backend quando i controlli sono verdi (`checksPass`). Render costruisce il backend da `backend/Dockerfile` e pubblica il risultato statico `frontend/dist`.

## Struttura del repository

```text
backend/   API Spring Boot, sicurezza, email, migrazioni e test Java
frontend/  App React, stili, PWA e test frontend
render.yaml  Blueprint dei servizi Render
```

Catalogo, prezzi, durate, orari settimanali e soglia fidelity sono definiti in `backend/src/main/java/com/verynails/Catalog.java`. La palette e il layout responsive sono in `frontend/src/style.css`.

## Prossimi miglioramenti possibili

- **Cookie `HttpOnly`:** ridurrebbe l’esposizione del token a JavaScript; richiede una configurazione dei domini frontend/API compatibile, oltre a CORS e protezione CSRF.
- **MFA per l’amministrazione:** aggiungere un secondo fattore per proteggere l’account del negozio.
- **Report esportabili:** aggiungere download CSV e filtri più dettagliati ai riepiloghi già disponibili.
- **Promemoria SMS:** collegare un provider dedicato come canale aggiuntivo alle email.
