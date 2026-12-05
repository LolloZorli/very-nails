# Very Nails

Prenotazioni + fidelity card. Spring Boot 3 (Java 21) · React (Vite) · PostgreSQL su Neon · Render · GitHub Actions.
Spring serve anche il frontend: un solo servizio su Render.

## Messa online
1. **Neon** (neon.tech): crea un progetto gratuito. Dalla connection string `postgresql://UTENTE:PASSWORD@HOST/NOME?sslmode=require` ricava:
   - `DB_URL` = `jdbc:postgresql://HOST/NOME?sslmode=require`
   - `DB_USER` = UTENTE · `DB_PASSWORD` = PASSWORD
2. **GitHub**: carica tutto il contenuto di questa cartella (compresa `.github`) in un repository, branch `main`.
3. **Render**: *New → Blueprint* sul repository. Inserisci `DB_URL`, `DB_USER`, `DB_PASSWORD`, `ADMIN_PHONE` (telefono di Veronica) e `ADMIN_PASSWORD` (la sua password).
4. **Deploy automatico**: Render → servizio → *Settings → Deploy Hook*, copia l'URL; GitHub → *Settings → Secrets → Actions* → secret `RENDER_DEPLOY_HOOK`.
5. Veronica accede con `ADMIN_PHONE`/`ADMIN_PASSWORD` e vede l'**Agenda**; le clienti si registrano da sole.

## Provarla sul computer
Backend: `cd backend && DB_URL=... DB_USER=... DB_PASSWORD=... ADMIN_PHONE=... ADMIN_PASSWORD=... mvn spring-boot:run`
Frontend: `cd frontend && npm install && npm run dev` (apre http://localhost:5173)

## Controlli automatici
GitHub Actions esegue la build del frontend e `mvn verify` sul backend (inclusi i test) a ogni pull request e push su `main`. In locale: `cd frontend && npm ci && npm run build` e `cd backend && mvn verify`.

## Dove modificare
- Le prenotazioni arrivano come **richieste**: Veronica le conferma (o cambia orario/durata) dalla sezione Agenda.
- Prezzi, durate, orari (lun-ven: 9-13 e 14-18), soglia fidelity (5): `backend/src/main/java/com/verynails/Catalog.java`
- Colori: `frontend/src/style.css` (variabili in cima)
