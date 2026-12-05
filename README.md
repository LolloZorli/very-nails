# Very Nails

Prenotazioni + fidelity card. Spring Boot 3 (Java 21) · React (Vite) · PostgreSQL su Neon · Render · GitHub Actions.
Spring serve anche il frontend: un solo servizio su Render.

## Messa online
1. **Neon** (neon.tech): crea un progetto gratuito. Dalla connection string `postgresql://UTENTE:PASSWORD@HOST/NOME?sslmode=require` ricava:
   - `DB_URL` = `jdbc:postgresql://HOST/NOME?sslmode=require`
   - `DB_USER` = UTENTE · `DB_PASSWORD` = PASSWORD
2. **GitHub**: carica tutto il contenuto di questa cartella (compresa `.github`) in un repository, branch `main`.
3. **Render**: *New → Blueprint* sul repository. Inserisci `DB_URL`, `DB_USER`, `DB_PASSWORD`, `ADMIN_PHONE` (telefono di Veronica), `ADMIN_PASSWORD` (password di almeno 10 caratteri) e `ADMIN_EMAIL`. `APP_SECRET` viene generato dal Blueprint.
4. **Deploy automatico**: Render → servizio → *Settings → Deploy Hook*, copia l'URL; GitHub → *Settings → Secrets → Actions* → secret `RENDER_DEPLOY_HOOK`.
5. Veronica accede con `ADMIN_PHONE`/`ADMIN_PASSWORD` e vede l'**Agenda**; le clienti si registrano da sole.

## Provarla sul computer
Backend: `cd backend && DB_URL=... DB_USER=... DB_PASSWORD=... ADMIN_PHONE=... ADMIN_PASSWORD=... mvn spring-boot:run`
Frontend: `cd frontend && npm install && npm run dev` (apre http://localhost:5173)

## CI, immagini Docker e deploy
GitHub Actions esegue in parallelo la build del frontend e `mvn verify` sul backend (inclusi i test) a ogni pull request e push su qualsiasi branch. Se entrambi passano, un push sul branch predefinito costruisce l'immagine Docker e la pubblica su GitHub Container Registry (GHCR) con i tag `latest` e `sha-<commit>`. Poi viene avviato il deploy Render tramite il secret `RENDER_DEPLOY_HOOK`.

L'immagine si trova in `ghcr.io/<proprietario>/<repository>`. GitHub crea i nuovi pacchetti container come **privati**: per renderli scaricabili pubblicamente, dopo la prima pubblicazione apri il pacchetto in GitHub → **Package settings** → **Change visibility** → **Public**. Il deploy Render attuale continua a costruire dal repository; l'immagine GHCR è pubblicata come artefatto versionato.

In locale: `cd frontend && npm ci && npm run build` e `cd backend && mvn verify`.

## Dove modificare
- Le prenotazioni arrivano come **richieste**: Veronica le conferma (o cambia orario/durata) dalla sezione Agenda.
- Le clienti inseriscono l'email per ricevere richiesta ricevuta, conferma e annullamento. Per attivare l'invio configura `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` e `MAIL_FROM`; `ADMIN_EMAIL` riceve le nuove richieste. Senza SMTP, l'app continua a funzionare ma non invia email.
- Dati mostrati alle clienti e regola di cancellazione: `STORE_NAME`, `STORE_ADDRESS`, `STORE_PHONE`, `STORE_EMAIL`, `CANCELLATION_POLICY` e `PRIVACY_URL`. Inserisci l'URL della tua informativa privacy prima di pubblicare l'app.
- Veronica può chiudere una giornata dalla sezione Agenda; le date chiuse non mostrano orari prenotabili. Gli orari settimanali e il listino restano definiti in `backend/src/main/java/com/verynails/Catalog.java`.
- Le password nuove devono avere almeno 10 caratteri. Dalla scheda Account si possono cambiare email e password; il recupero password automatico richiede ancora un flusso di verifica email.
- Prezzi, durate, orari (lun-ven: 9-13 e 14-18), soglia fidelity (5): `backend/src/main/java/com/verynails/Catalog.java`
- Colori: `frontend/src/style.css` (variabili in cima)
