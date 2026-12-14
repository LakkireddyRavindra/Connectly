# Connectly frontend

Run the Spring Boot backend on port 8080 with its database and JWT environment variables. Set FRONTEND_ORIGIN to http://localhost:5173. From this directory run the following commands with Node 20.15 or later.

```sh
npm ci
npm run dev
```

Open http://localhost:5173. Vite proxies /api and /ws to the backend. To change the upstream set CONNECTLY_BACKEND in the Vite process environment before starting it. Production needs an HTTPS reverse proxy for those routes, WebSocket upgrade support, and an index.html fallback for client-side routes. Never put backend credentials in Vite variables.

## Session behavior

Access and refresh tokens live in JavaScript memory per tab. Reloading or closing the tab ends the local session. localStorage would survive reloads and make a reusable refresh credential available to scripts in later visits. Memory shortens that exposure but scripts executing in the running page could still misuse the session. Avoid untrusted scripts. Sign out explicitly to revoke the refresh family. Access JWTs remain valid until expiry.

Axios shares a single in-flight refresh across requests and STOMP reconnects. A failed refresh sends the user back to sign-in. A blocked connection retries automatically. Chat resync uses afterId and earlier history uses beforeId. Live typing clears on timeout. Presence is best effort. Receipt indicators reflect live events because history currently omits receipt state.

Selecting a file sends it immediately. Cancelling an in-flight upload cannot undo a server commit. Check history before retrying. Private media uses authorized Axios requests and revocable blob URLs. Videos download on demand in full before playing. The app never places a JWT in a URL.

## Checks

Run npm test for session rotation and history merging. Run npm run build for a production bundle. Dependencies include React Router for navigation, Axios for HTTP and upload progress, Bootstrap for layout and form controls, STOMP.js for real-time events, Lucide icons and locally bundled Manrope fonts.
