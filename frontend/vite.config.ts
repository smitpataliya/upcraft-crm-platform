import path from 'node:path';
import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

/**
 * Vite configuration for Upcraft CRM SPA.
 * Proxies `/api` requests to the Spring Boot backend on localhost:8080 during development
 * so same-origin HttpOnly cookies work without CORS.
 */
const securityHeaders = {
  'Referrer-Policy': 'no-referrer',
  'X-Content-Type-Options': 'nosniff',
  // `frame-ancestors` cannot be set from a meta tag; this header gives dev and preview the same
  // clickjacking protection the production proxy must send (see README, "Production hosting").
  'X-Frame-Options': 'DENY',
};

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: {
      '@': path.resolve(import.meta.dirname, './src'),
    },
  },
  build: {
    // The page policy allows fonts only from 'self' (index.html), and a data: URI is not 'self'.
    // Without this, Vite inlines the small font files as data: URIs and the browser blocks them.
    assetsInlineLimit: 0,
  },
  preview: {
    headers: securityHeaders,
  },
  server: {
    port: 5173,
    headers: securityHeaders,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
});
