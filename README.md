# Very Nails

Prenotazioni + fidelity card. Spring Boot 3 (Java 21) · React (Vite) · PostgreSQL su Neon · Render · GitHub Actions.
Backend Spring Boot su Render Web Service Docker; frontend React/Vite su Render Static Site.

## Messa online
1. **Neon**: crea un progetto e copia i dati di connessione. Se Neon mostra una URL come `postgresql://UTENTE:PASSWORD@HOST/NOME?sslmode=require`, imposta su Render:
   - `DB_URL` = `jdbc:postgresql://HOST/NOME?sslmode=require` (aggiungi `jdbc:` e sostituisci `postgresql://` con `jdbc:postgresql://`)
   - `DB_USER` = UTENTE
   - `DB_PASSWORD` = PASSWORD
2. **Render**: scegli *New → Blueprint* e collega il repository sulla branch `master`. Il Blueprint crea `very-nails-be` come Web Service Docker e `very-nails-fe` come Static Site. Inserisci i tre valori Neon, `ADMIN_PHONE` (almeno 6 cifre), `ADMIN_PASSWORD` (almeno 10 caratteri, password iniziale), `ADMIN_EMAIL` e l'origine frontend `FRONTEND_URL` quando richiesta.
3. `APP_SECRET` viene generato automaticamente. Inserisci i contatti e le policy del negozio, incluso `PRIVACY_URL`, prima di pubblicare. Per notifiche e recupero password configura `MAIL_FROM` e `BREVO_API_KEY` (API HTTPS di Brevo, utilizzabile anche con il piano gratuito Render). Il backend supporta anche SMTP con `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME` e `MAIL_PASSWORD`, ma i Web Service gratuiti Render bloccano le porte SMTP 25, 465 e 587. Il backend è configurato a Francoforte; lo Static Site viene servito dalla CDN Render.
4. Verifica che `FRONTEND_URL` nel backend corrisponda all'origine HTTPS effettiva assegnata allo Static Site, senza path o slash finale. Se il dominio non è ancora visibile quando il Blueprint lo richiede, aggiornalo nelle variabili del backend appena Render lo assegna e redeploya il backend. Serve per CORS e per i link di recupero password. `VITE_API_BASE_URL` è derivato automaticamente da Render dall'URL HTTPS pubblico del backend (`RENDER_EXTERNAL_URL`); non occorre copiarlo a mano.
5. La CI verifica le push e le pull request verso `collaudo` e `master`. Render è collegato a `master` e usa `autoDeployTrigger: checksPass`: i servizi si aggiornano solo dopo il completamento positivo dei controlli GitHub. `collaudo` esegue i controlli ma non è una branch di deploy. Il backend risponde su `/api/catalog`.

Al primo avvio, Flyway crea lo schema Neon. Se il database contiene già le tabelle create dalle versioni precedenti dell'app, Flyway le adotta al livello baseline 1 e applica le migrazioni successive per email, chiusure, recupero password e revoca delle sessioni al cambio password. Hibernate controlla lo schema senza modificarlo (`ddl-auto=validate`). Non cancellare `flyway_schema_history`.

## Provarla sul computer
Backend: imposta `DB_URL`, `DB_USER`, `DB_PASSWORD`, `ADMIN_PHONE`, `ADMIN_PASSWORD`, `APP_SECRET` (almeno 32 caratteri casuali) e `FRONTEND_URL=http://localhost:5173`, poi esegui `cd backend && mvn spring-boot:run`.
Frontend: `cd frontend && npm ci && npm run dev` (apre http://localhost:5173). In sviluppo Vite inoltra `/api` al backend su `http://localhost:8080`; non impostare `VITE_API_BASE_URL` in locale.

## Installarla come app (PWA)
Apri il sito pubblicato da Chrome su Android o da Safari su iPhone e scegli **Installa app** / **Aggiungi alla schermata Home** dal menu di condivisione del browser. Very Nails si apre a schermo intero con la sua icona. Prenotazioni, login e agenda richiedono comunque una connessione internet.

## CI, sicurezza e deploy
GitHub Actions esegue `mvn -B verify` con Java 21, `npm ci`, `npm test` e `npm run build` con Node 22, la build Docker del backend e le scansioni Gitleaks e Trivy (SARIF). Trivy blocca la pipeline per vulnerabilità HIGH/CRITICAL con fix disponibili; i risultati SARIF sono caricati in Code scanning. Per repository appartenenti a un'organizzazione, Gitleaks richiede anche il secret Actions `GITLEAKS_LICENSE`; per account personali non serve. Le pull request e le push a `collaudo` e `master` eseguono i controlli.

Render costruisce il backend dal `backend/Dockerfile` e il frontend come Static Site, pubblicando `frontend/dist`. Il workflow valida la build Docker ma non pubblica immagini GHCR: Render costruisce direttamente dai sorgenti. I deploy hook e i secret `RENDER_BE_DEPLOY_HOOK`/`RENDER_FE_DEPLOY_HOOK` non sono più usati e possono essere rimossi dalle Actions secrets. Render monitora i controlli GitHub e deploya i due servizi collegati a `master` solo quando passano (`checksPass`).

La URL API del backend viene passata al build statico tramite riferimento Blueprint a `RENDER_EXTERNAL_URL`, così resta HTTPS e segue il dominio Render effettivo. `FRONTEND_URL` resta da impostare manualmente sull'origine HTTPS del frontend: il backend la usa per CORS e per i link di recupero password. Se cambi dominio, aggiornala nel backend e sincronizza il Blueprint; la modifica a `VITE_API_BASE_URL` viene aggiornata al successivo sync e build del frontend.

In locale: `cd frontend && npm ci && npm test && npm run build` e `cd backend && mvn verify`.

## Dove modificare
- Le prenotazioni arrivano come **richieste**: Veronica le conferma (o cambia orario/durata) dalla sezione Agenda.
- Le clienti inseriscono l'email per ricevere richiesta ricevuta, conferma e annullamento. Per l'invio su Render Free configura `BREVO_API_KEY` e `MAIL_FROM`; `ADMIN_EMAIL` riceve le nuove richieste. Se `BREVO_API_KEY` è impostata, il backend usa l'API HTTPS di Brevo; altrimenti usa SMTP se configurato.
- Il recupero password invia un link monouso valido 30 minuti. Funziona dopo aver configurato l'invio email e l'URL frontend `FRONTEND_URL`.
- Dati mostrati alle clienti e regola di cancellazione: `STORE_NAME`, `STORE_ADDRESS`, `STORE_PHONE`, `STORE_EMAIL`, `CANCELLATION_POLICY` e `PRIVACY_URL`. Inserisci l'URL della tua informativa privacy prima di pubblicare l'app.
- Veronica può chiudere una giornata dalla sezione Agenda; le date chiuse non mostrano orari prenotabili. Gli orari settimanali e il listino restano definiti in `backend/src/main/java/com/verynails/Catalog.java`.
- Le password nuove devono avere almeno 10 caratteri. Dalla scheda Account si possono cambiare email e password. Per recuperare la password serve accesso alla casella email associata all’account.
- La password admin viene inizializzata da `ADMIN_PASSWORD` solo alla prima creazione/promozione dell'account; le modifiche successive restano salvate anche dopo un riavvio.
- Prezzi, durate, orari (lun-ven: 9-13 e 14-18), soglia fidelity (5): `backend/src/main/java/com/verynails/Catalog.java`
- Colori: `frontend/src/style.css` (variabili in cima)
