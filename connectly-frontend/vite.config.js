import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

const backend = process.env.CONNECTLY_BACKEND || "http://127.0.0.1:8080";
const proxy = {
  "/api": { target: backend },
  "/ws": { target: backend, ws: true },
};
export default defineConfig({
  plugins: [react()],
  server: { port: 5173, strictPort: true, proxy },
  preview: { proxy },
});
