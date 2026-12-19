# Connectly on Render and Supabase

Use one Render Docker web service. Spring serves the React build, API and WebSocket endpoint on one HTTPS origin. Keep the service at one instance because presence and chat notifications use an in-process broker.

## Supabase

1. Use a dedicated project. In Storage, create a **private** bucket named `connectly-media`. Leave public access off and allow the binary upload content type. This bucket is exclusively for Connectly. Unreferenced UUID objects older than a day are eligible for cleanup.
2. In **Connect**, select the shared **Session pooler** on port 5432. Copy only the hostname for `SUPABASE_DB_HOST`. Set `SUPABASE_PROJECT_REF` to the project reference, the part after `postgres.` in the pooler username.
3. Under Project Settings → API Keys, create a server-side secret key (`sb_secret_`) for `SUPABASE_SECRET_KEY`. Keep this key private. It bypasses storage access policies. The server checks chat membership before delivering files.
4. Set `DB_PASSWORD` only through the runtime environment. Keep credentials out of the JDBC URL, repository, frontend, build arguments, screenshots and logs.
5. Flyway creates the `connectly` schema on first startup. Keep it out of Data API exposed schemas. The app connects to the postgres database with the session pooler and uses the extensions schema for pg_trgm. Existing local chats and files are not migrated.

## Render

Use either a Blueprint from this branch with `render.yaml` or the manual Web Service form. Create only one service.

- Select branch `phase-render-supabase`, Docker, Frankfurt and Free. Leave Root Directory blank. Use `./Dockerfile` and build context `.`. Leave the Docker command empty.
- Add the four Supabase variables above in the Render environment. For manual setup also generate a persistent random `JWT_SECRET` of at least 32 bytes using Render. The Blueprint generates this automatically.
- Use `/api/health` as the health check. Leave `FRONTEND_ORIGIN` unset for same-origin traffic. The image sets the render profile and listens on Render’s PORT.
- Verify the health endpoint returns UP. Open /login, register two test users in separate browser profiles, exchange a message, upload a photo, and confirm it survives a restart. Confirm a third account cannot read the conversation attachment.

Free instances sleep when idle. Expect startup delay and WebSocket reconnection. Monitor database, storage and egress quotas. Free storage limits may be lower than the app's maximum video size. The health endpoint checks liveness only.
