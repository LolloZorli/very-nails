# Very Nails

Prenotazioni + fidelity card. Spring Boot 3 (Java 21) · React (Vite) · PostgreSQL su Neon · Render · GitHub Actions.
Backend Spring Boot su Render Web Service Docker; frontend React/Vite su Render Static Site.

## Messa online
1. **Neon**: crea un progetto e copia i dati di connessione. Se Neon mostra una URL come `postgresql://UTENTE:PASSWORD@HOST/NOME?sslmode=require`, imposta su Render:
   - `DB_URL` = `jdbc:postgresql://HOST/NOME?sslmode=require` (aggiungi `jdbc:` e sostituisci `postgresql://` con `jdbc:postgresql://`)
   - `DB_USER` = UTENTE
   - `DB_PASSWORD` = PASSWORD
2. **Render**: scegli *New → Blueprint* e collega il repository sulla branch `master`, come la CI. Il Blueprint crea `very-nails-be` come Web Service Docker e `very-nails-fe` come Static Site. Inserisci i tre valori Neon, `ADMIN_PHONE` e `ADMIN_PASSWORD` (almeno 10 caratteri) e `ADMIN_EMAIL`.
3. `APP_SECRET` viene generato automaticamente. Inserisci i contatti e le policy del negozio, incluso `PRIVACY_URL`, prima di pubblicare. SMTP (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`) è facoltativo, ma necessario per notifiche e recupero password. Il backend è configurato a Francoforte; lo Static Site viene servito dalla CDN Render.
4. Dopo che Render mostra i domini assegnati, imposta `FRONTEND_URL` nel backend e `VITE_API_BASE_URL` nello Static Site usando le origini HTTPS effettive, solo schema e host, senza path o slash finale. Il backend usa `FRONTEND_URL` per CORS e link di recupero password; Vite incorpora `VITE_API_BASE_URL` nella build, quindi una modifica a questo valore richiede una nuova build/deploy frontend.
5. Copia i Deploy Hook dei due servizi. Salvali in GitHub → *Settings → Secrets and variables → Actions* come `RENDER_BE_DEPLOY_HOOK` e `RENDER_FE_DEPLOY_HOOK`.
6. Dopo aver configurato le due origini e i hook, attendi il prossimo push su `master`: la CI testa e costruisce entrambi i componenti, poi avvia i deploy indipendenti. Le pull request verificano build e test ma non eseguono deploy. Il backend risponde su `/api/catalog`.

Al primo avvio, Flyway crea lo schema Neon. Se il database contiene già le tabelle create dalle versioni precedenti dell'app, Flyway le adotta al livello baseline 1 e applica le migrazioni successive per email, chiusure e recupero password. Hibernate controlla lo schema senza modificarlo (`ddl-auto=validate`). Non cancellare `flyway_schema_history`.

## Provarla sul computer
Backend: imposta `DB_URL`, `DB_USER`, `DB_PASSWORD`, `ADMIN_PHONE`, `ADMIN_PASSWORD`, `APP_SECRET` (almeno 32 caratteri casuali) e `FRONTEND_URL=http://localhost:5173`, poi esegui `cd backend && mvn spring-boot:run`.
Frontend: `cd frontend && npm ci && npm run dev` (apre http://localhost:5173). In sviluppo Vite inoltra `/api` al backend su `http://localhost:8080`; non impostare `VITE_API_BASE_URL` in locale.

## CI, immagini Docker e deploy
GitHub Actions esegue in parallelo test/build del backend e build del frontend sui push a `master` e sulle pull request con destinazione `master`. Sul backend costruisce e pubblica su GHCR l'immagine `ghcr.io/<proprietario>/<repository>-be`, taggata `latest` e `sha-<commit>`, poi invoca il deploy hook Render. Il frontend è una Static Site: Actions non costruisce né pubblica un'immagine Docker, e invoca il suo deploy hook solo dopo la build npm. I deploy sono indipendenti e si avviano solo sui push a `master`.

Render costruisce il backend dal `backend/Dockerfile`; l'immagine GHCR è un artefatto versionato separato e non è richiesta al servizio Render. Il frontend statico viene compilato con `npm ci` e `npm run build`, pubblicando `frontend/dist`; non richiede un'immagine o un web server Docker.

In locale: `cd frontend && npm ci && npm run build` e `cd backend && mvn verify`.

## Dove modificare
- Le prenotazioni arrivano come **richieste**: Veronica le conferma (o cambia orario/durata) dalla sezione Agenda.
- Le clienti inseriscono l'email per ricevere richiesta ricevuta, conferma e annullamento. Per attivare l'invio configura `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` e `MAIL_FROM`; `ADMIN_EMAIL` riceve le nuove richieste. Senza SMTP, l'app continua a funzionare ma non invia email.
- Il recupero password invia un link monouso valido 30 minuti. Funziona solo dopo aver configurato SMTP e l'URL frontend `FRONTEND_URL`.
- Dati mostrati alle clienti e regola di cancellazione: `STORE_NAME`, `STORE_ADDRESS`, `STORE_PHONE`, `STORE_EMAIL`, `CANCELLATION_POLICY` e `PRIVACY_URL`. Inserisci l'URL della tua informativa privacy prima di pubblicare l'app.
- Veronica può chiudere una giornata dalla sezione Agenda; le date chiuse non mostrano orari prenotabili. Gli orari settimanali e il listino restano definiti in `backend/src/main/java/com/verynails/Catalog.java`.
- Le password nuove devono avere almeno 10 caratteri. Dalla scheda Account si possono cambiare email e password. Per recuperare la password serve accesso alla casella email associata all’account.
- Prezzi, durate, orari (lun-ven: 9-13 e 14-18), soglia fidelity (5): `backend/src/main/java/com/verynails/Catalog.java`
- Colori: `frontend/src/style.css` (variabili in cima)
