import { defineConfig, devices } from '@playwright/test';

/**
 * Адрес стенда: Vite :5173 по умолчанию; для полного Docker-стека —
 * E2E_BASE_URL=http://localhost:${APP_PORT} (по умолчанию http://localhost).
 */
const baseURL = process.env.E2E_BASE_URL ?? 'http://localhost:5173';
// Замедление действий браузера, чтобы успеть разглядеть шаги: SLOWMO (мс).
const slowMo = Number(process.env.SLOWMO ?? 0) || 0;
// Slow-mo удлиняет прогон: даём тесту запас времени сверх стандартных 30 с.
const testTimeout = 30_000 + slowMo * 100;

export default defineConfig({
  testDir: './e2e',
  timeout: testTimeout,
  outputDir: 'test-results',
  // Одна общая БД на локальном стенде: тесты идут последовательно.
  fullyParallel: false,
  workers: 1,
  forbidOnly: Boolean(process.env.CI),
  // Ретрай нужен, чтобы trace: 'on-first-retry' записывался и на локальном стенде.
  retries: 1,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL,
    locale: 'ru-RU',
    viewport: { width: 1280, height: 800 },
    trace: 'on-first-retry',
    video: 'retain-on-failure',
    screenshot: 'only-on-failure',
    launchOptions: { slowMo },
  },
  projects: [
    {
      name: 'chromium',
      use: {
        ...devices['Desktop Chrome'],
        locale: 'ru-RU',
        viewport: { width: 1280, height: 800 },
      },
    },
  ],
});
