import { defineConfig } from '@playwright/test';

/**
 * Playwright configuration for the owner-run smoke test against the REAL backend (plan F-14).
 * The backend must already be running on port 8080; this starts only the Vite dev server, which
 * proxies /api to it so the refresh cookie stays same-origin. See README, "Smoke test".
 */
export default defineConfig({
  testDir: 'e2e',
  timeout: 60_000,
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list']],
  use: {
    baseURL: process.env.SMOKE_BASE_URL ?? 'http://localhost:5173',
    // Traces and videos would record the typed password, so they stay off.
    trace: 'off',
    video: 'off',
    screenshot: 'off',
    // Optional: use an already installed Chrome/Chromium instead of the one `playwright install` fetches.
    launchOptions: { executablePath: process.env.SMOKE_BROWSER_PATH || undefined },
  },
  webServer: process.env.SMOKE_BASE_URL
    ? undefined
    : {
        command: 'npm run dev -- --strictPort',
        url: 'http://localhost:5173',
        reuseExistingServer: true,
        timeout: 60_000,
      },
});
