import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
	testDir: './e2e',
	fullyParallel: false,
	retries: 0,
	reporter: 'list',
	use: {
		baseURL: process.env.PLAYWRIGHT_BASE_URL ?? 'http://localhost:3000',
		...devices['Desktop Chrome'],
		viewport: { width: 1280, height: 800 },
		timezoneId: 'Asia/Kolkata',
		screenshot: 'only-on-failure'
	},
	projects: [
		{
			name: 'chromium',
			use: {
				...devices['Desktop Chrome'],
				browserName: 'chromium',
				viewport: { width: 1280, height: 800 },
				timezoneId: 'Asia/Kolkata'
			}
		}
	]
});
