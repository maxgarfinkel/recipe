import {defineConfig, devices} from '@playwright/test';

// Runs against the stack scripts/e2e/run.sh starts (`make e2e`). To run against another stack, e.g. `make up`:
//   E2E_BASE_URL=http://localhost:5173 npx playwright test
// Tests share one database, so they run one at a time and each creates the data it changes.
export default defineConfig({
    testDir: './tests',
    fullyParallel: false,
    workers: 1,
    retries: 0,
    forbidOnly: true,
    timeout: 30_000,
    expect: {timeout: 10_000},
    outputDir: '../build/e2e/results',
    reporter: [
        ['list'],
        ['html', {outputFolder: '../build/e2e/report', open: 'never'}],
    ],
    use: {
        baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:14173',
        trace: 'retain-on-failure',
        screenshot: 'only-on-failure',
        video: 'off',
    },
    projects: [
        {name: 'chromium', use: {...devices['Desktop Chrome']}},
    ],
});
