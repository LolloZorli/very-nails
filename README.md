# Very Nails

Prenotazioni + fidelity card. Spring Boot 3 (Java 21) · React (Vite) · PostgreSQL su Neon · Render · GitHub Actions.
Frontend React/Nginx e backend Spring Boot sono due immagini e due servizi Render distinti.

## Messa online
1. **Neon**: crea un progetto e copia i dati di connessione. Se Neon mostra una URL come `postgresql://UTENTE:PASSWORD@HOST/NOME?sslmode=require`, imposta su Render:
   - `DB_URL` = `jdbc:postgresql://HOST/NOME?sslmode=require` (aggiungi `jdbc:` e sostituisci `postgresql://` con `jdbc:postgresql://`)
   - `DB_USER` = UTENTE
   - `DB_PASSWORD` = PASSWORD
2. **Render**: scegli *New → Blueprint* e collega il repository. Il Blueprint crea `very-nails-be` e `very-nails-fe` a Francoforte. Nel form inserisci i tre valori Neon, `ADMIN_PHONE`, `ADMIN_PASSWORD` (almeno 10 caratteri), `ADMIN_EMAIL` e i contatti/policy richiesti. `APP_SECRET` viene generato automaticamente. Il frontend inoltra `/api` all'URL pubblico HTTPS del backend (valore iniziale `https://very-nails-be.onrender.com`); se Render assegna un URL diverso, aggiorna `BACKEND_URL` nel servizio `very-nails-fe`. I servizi web gratuiti non possono ricevere richieste dalla rete privata Render, quindi il proxy usa l'URL pubblico dell'API.
3. Dopo la creazione, copia il Deploy Hook di ciascun servizio. Salvali in GitHub → *Settings → Secrets and variables → Actions* come `RENDER_BE_DEPLOY_HOOK` e `RENDER_FE_DEPLOY_HOOK`.
4. Attendi che il workflow GitHub Actions termini. Veronica accede dall'URL del servizio frontend con `ADMIN_PHONE`/`ADMIN_PASSWORD`; le clienti si registrano dall'app.

Al primo avvio, Flyway crea lo schema Neon. Se il database contiene già le tabelle create dalle versioni precedenti dell'app, Flyway le adotta al livello baseline 1 e applica le migrazioni successive per email, chiusure e recupero password. Hibernate controlla lo schema senza modificarlo (`ddl-auto=validate`). Non cancellare `flyway_schema_history`.

## Provarla sul computer
Backend: `cd backend && DB_URL=... DB_USER=... DB_PASSWORD=... ADMIN_PHONE=... ADMIN_PASSWORD=... APP_SECRET="inserisci-un-segreto-casuale-di-almeno-32-caratteri" mvn spring-boot:run`
Frontend: `cd frontend && npm install && npm run dev` (apre http://localhost:5173)

## CI, immagini Docker e deploy
GitHub Actions esegue in parallelo la build e il deploy di frontend e backend, solo sui push a `master` e sulle pull request con destinazione `master`. Ogni immagine viene testata, pubblicata e inviata al proprio deploy hook Render in un job indipendente: un deploy FE non attende né avvia il deploy BE e viceversa.

Le immagini sono `ghcr.io/<proprietario>/<repository>-be` e `ghcr.io/<proprietario>/<repository>-fe`, ognuna con tag `latest` e `sha-<commit>`. GitHub crea i pacchetti GHCR come privati; puoi rendere pubblici entrambi da GitHub → pacchetto → **Package settings** → **Change visibility** → **Public**. Render costruisce i due servizi dai rispettivi Dockerfile nel repository; GHCR conserva le immagini versionate.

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
