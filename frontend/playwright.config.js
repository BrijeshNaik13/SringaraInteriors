import { defineConfig, devices } from '@playwright/test'

const ciWebServer = {
  command: 'node ./node_modules/vite/bin/vite.js --config vite.playwright.config.js --host 127.0.0.1 --port 5174',
  url: 'http://127.0.0.1:5174',
  reuseExistingServer: false,
  timeout: 30_000,
}

// Uses Playwright's isolated Chromium profile and a local frontend server.
// Set PLAYWRIGHT_BACKEND_ORIGIN to point at the backend under test when needed.
export default defineConfig({
  testDir: './tests/e2e',
  fullyParallel: false,
  reporter: 'list',
  use: {
    baseURL: 'http://127.0.0.1:5174',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    ...devices['Desktop Chrome'],
  },
  projects: [
    { name: 'chromium', use: { ...devices['Desktop Chrome'] } },
  ],
  // Local runs must use a separately started Vite process, avoiding Playwright's
  // Windows process-tree teardown. CI still starts and owns an isolated server.
  webServer: process.env.CI ? ciWebServer : undefined,
})
