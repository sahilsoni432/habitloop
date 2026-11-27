import { expect, test } from '@playwright/test';
import { mkdirSync } from 'node:fs';
import path from 'node:path';

const screenshotDirectory = path.resolve(process.cwd(), '../docs/walkthrough');
mkdirSync(screenshotDirectory, { recursive: true });

async function capture(
	page: import('@playwright/test').Page,
	fileName: string,
	options: { fullPage?: boolean; mask?: import('@playwright/test').Locator[] } = {}
) {
	await page.evaluate(() => {
		document.documentElement.style.scrollBehavior = 'auto';
		window.scrollTo(0, 0);
	});
	await page.screenshot({
		path: path.join(screenshotDirectory, fileName),
		fullPage: options.fullPage,
		mask: options.mask,
		maskColor: '#ffe27a'
	});
}

async function chooseTimezone(page: import('@playwright/test').Page, timezone: string) {
	const trigger = page.getByRole('button', { name: /Timezone:.*Change/ });
	await trigger.click();
	await expect(page.locator('.timezone-picker')).toBeVisible();
	await page.mouse.click(10, 10);
	await expect(page.locator('.timezone-picker')).toHaveCount(0);
	await trigger.click();
	await page.getByRole('searchbox', { name: 'Search city or timezone' }).fill(timezone);
	await page.getByRole('option', { name: new RegExp(timezone.replace('/', '\\/')) }).click();
}

async function chooseSelectOption(
	page: import('@playwright/test').Page,
	label: string,
	option: string
) {
	await page.getByRole('button', { name: label, exact: true }).click();
	await page.getByRole('option', { name: option, exact: true }).click();
}

async function chooseToday(page: import('@playwright/test').Page, label: string) {
	const trigger = page.getByRole('button', { name: label, exact: true });
	await trigger.click();
	await expect(page.getByRole('dialog', { name: label })).toBeVisible();
	if (label === 'Start date') {
		await page.keyboard.press('Escape');
		await expect(page.getByRole('dialog', { name: label })).toHaveCount(0);
		await trigger.click();
	}
	await page.getByRole('dialog', { name: label }).getByRole('button', { name: 'Today' }).click();
}

async function chooseTime(page: import('@playwright/test').Page, label: string, hour: number) {
	const trigger = page.getByRole('button', { name: label, exact: true });
	await trigger.click();
	await expect(page.locator('.time-popover')).toBeVisible();
	await page.keyboard.press('Escape');
	await expect(page.locator('.time-popover')).toHaveCount(0);
	await trigger.click();
	await page.locator('.hour-grid').getByRole('button', { name: String(hour).padStart(2, '0'), exact: true }).click();
	await page.locator('.minute-grid').getByRole('button', { name: '00', exact: true }).click();
}

function activityCard(page: import('@playwright/test').Page, name: string) {
	return page.locator('.activity-card').filter({
		has: page.getByRole('heading', { name, exact: true })
	});
}

test('the public guide loads while logged out', async ({ page }) => {
	const apiRequests: string[] = [];
	page.on('request', (request) => {
		if (new URL(request.url()).pathname.startsWith('/api/')) apiRequests.push(request.url());
	});

	const response = await page.goto('/about');
	expect(response?.status()).toBe(200);
	await expect(page).toHaveURL(/\/about$/);
	await expect(page.getByRole('heading', { name: /A little guide to HabitLoop/ })).toBeVisible();
	await expect(page.locator('.signed-out-guide')).toHaveText('Guide');
	await expect(page.getByRole('link', { name: 'Log in' })).toHaveAttribute('href', '/onboarding');
	await expect(page.getByRole('link', { name: 'Sign up' })).toHaveAttribute(
		'href',
		'/onboarding?mode=signup'
	);
	await expect(page.getByRole('navigation', { name: 'Main navigation' })).toHaveCount(0);
	await expect(page.locator('.mobile-tabs')).toHaveCount(0);
	await expect(page.getByRole('button', { name: 'Log out' })).toHaveCount(0);
	await expect(page.locator('.hero-cta')).toHaveAttribute(
		'href',
		'/onboarding?mode=signup'
	);
	expect(apiRequests).toEqual([]);

	for (const width of [375, 768, 1280]) {
		await page.setViewportSize({ width, height: 900 });
		const dimensions = await page.evaluate(() => ({
			documentWidth: document.documentElement.scrollWidth,
			viewportWidth: document.documentElement.clientWidth
		}));
		expect(dimensions.documentWidth, `/about overflows at ${width}px`).toBeLessThanOrEqual(
			dimensions.viewportWidth
		);
	}
});

test('register, build habits, review analytics, and accept a timing recommendation', async ({ page }) => {
	const consoleErrors: string[] = [];
	page.on('console', (message) => {
		if (message.type() === 'error') consoleErrors.push(message.text());
	});
	page.on('pageerror', (error) => consoleErrors.push(error.message));
	const unique = `${Date.now()}`;
	await page.goto('/onboarding?mode=signup');
	await page.waitForLoadState('networkidle');
	await page.getByLabel('Workspace name').fill('Walkthrough workspace');
	await page.getByLabel('Workspace slug').fill(`walkthrough-${unique}`);
	await page.getByLabel('Your name').fill('HabitLoop Demo');
	await page.getByLabel('Email').last().fill(`walkthrough-${unique}@example.test`);
	await page.locator('input[name="password"]').last().fill('HabitLoop-demo-2026!');
	await chooseTimezone(page, 'Asia/Kolkata');
	await capture(page, '01-register.png');
	await page.getByRole('button', { name: 'Create account' }).click();
	await expect(page).toHaveURL(/\/dashboard$/);
	await expect(page.getByRole('heading', { name: /Hey HabitLoop/ })).toBeVisible();
	await page.goto('/about');
	await expect(page.getByLabel('Signed-in account')).toContainText('HabitLoop Demo');
	await expect(page.locator('.avatar')).toHaveText('HD');
	await expect(page.locator('.hero-cta')).toHaveAttribute('href', '/dashboard');
	await page.goto('/dashboard');

	const preferredTime = await page.evaluate(() => (new Date().getHours() + 12) % 24);

	await page.getByLabel('Name', { exact: true }).fill('Morning run');
	await chooseTime(page, 'Preferred time', preferredTime);
	await chooseTimezone(page, 'Asia/Kolkata');
	await page.getByRole('button', { name: 'Add habit' }).click();
	await expect(page.getByRole('heading', { name: 'Morning run', exact: true })).toBeVisible();
	await capture(page, '02-create-morning-run.png');

	await page.getByRole('button', { name: '＋ New habit' }).click();
	await page.getByLabel('Name', { exact: true }).fill('Read 20 pages');
	const createActivityResponsePromise = page.waitForResponse(
		(response) => response.request().method() === 'POST' && new URL(response.url()).pathname === '/dashboard'
	);
	await page.getByRole('button', { name: 'Add habit' }).click();
	expect((await createActivityResponsePromise).status()).toBe(200);
	await expect(page.getByRole('heading', { name: 'Read 20 pages', exact: true })).toBeVisible();
	await capture(page, '03-create-reading.png');

	const readCard = activityCard(page, 'Read 20 pages');
	const runCard = activityCard(page, 'Morning run');
	await readCard.getByRole('button', { name: 'Missed', exact: true }).click();
	await expect(page.getByText("Logged as missed — tomorrow's a fresh start 💪", { exact: true })).toBeVisible();
	await runCard.getByRole('button', { name: '✓ Done', exact: true }).click();
	await expect(page.getByText('Logged! Nice work 🎉', { exact: true })).toBeVisible();
	await capture(page, '04-log-activity.png', { fullPage: true });

	await page.waitForTimeout(900);
	await page.getByRole('link', { name: 'Integrations' }).click();
	await expect(page).toHaveURL(/\/integrations$/);
	await expect(page.getByRole('heading', { name: /Your devices, connected/ })).toBeVisible();
	await chooseSelectOption(page, 'Activity', 'Morning run');
	await page.getByRole('button', { name: 'Link integration' }).click();
	const connection = page.locator('.connection-card').filter({ hasText: 'Morning run' });
	await expect(connection.getByText('Connected')).toBeVisible();
	await capture(page, '05-link-wearable.png', { mask: [page.locator('.secret-content code')] });

	const demoEventButton = connection.getByRole('button', { name: /Send demo event/ });
	for (let event = 0; event < 3; event += 1) {
		const demoEventResponsePromise = page.waitForResponse(
			(response) => response.request().method() === 'POST' && new URL(response.url()).pathname === '/integrations'
		);
		await demoEventButton.click();
		expect((await demoEventResponsePromise).status()).toBe(200);
	}
	await capture(page, '06-send-demo-events.png', { mask: [page.locator('.secret-content code')] });

	await page.getByRole('link', { name: 'Dashboard', exact: true }).click();
	await expect(page).toHaveURL(/\/dashboard$/);
	const chart = page.locator('hl-chart-widget');
	await expect(chart.locator('svg.desktop-chart')).toBeVisible();
	await expect(chart.locator('svg.desktop-chart rect')).not.toHaveCount(0);
	await capture(page, '07-dashboard-analytics.png', { fullPage: true });

	await expect(async () => {
		await page.goto('/recommendations');
		await expect(page.getByRole('heading', { name: /Better time for Morning run/ })).toBeVisible({
			timeout: 3000
		});
	}).toPass({ timeout: 60_000, intervals: [1500] });
	await capture(page, '08-timing-recommendation.png');
	const acceptResponsePromise = page.waitForResponse(
		(response) => response.request().method() === 'POST' && new URL(response.url()).pathname === '/recommendations'
	);
	await page.getByRole('button', { name: 'Accept', exact: true }).click();
	const acceptResponse = await acceptResponsePromise;
	expect(acceptResponse.status()).toBe(200);
	await page.goto('/recommendations');
	await page.getByText(/Past ideas/).click();
	await expect(page.getByText('Accepted', { exact: true })).toBeVisible();
	await capture(page, '09-accept-recommendation.png');

	await page.getByRole('link', { name: 'Dashboard', exact: true }).click();
	const updatedReadCard = activityCard(page, 'Read 20 pages');
	await updatedReadCard.locator('.action-menu > summary').click();
	await updatedReadCard.getByRole('button', { name: 'Mark complete' }).click();
	await expect(page.getByRole('heading', { name: 'Completed habits' })).toBeVisible();
	const completedRead = page.locator('.completed-list li').filter({
		hasText: 'Read 20 pages'
	});
	await expect(completedRead).toContainText('Read 20 pages');
	await expect(completedRead.getByText('Completed ✓')).toBeVisible();
	await capture(page, '10-complete-reading.png', { fullPage: true });

	for (const width of [375, 768, 1280]) {
		await page.setViewportSize({ width, height: 900 });
		for (const route of ['/dashboard', '/challenges', '/integrations', '/recommendations']) {
			await page.goto(route);
			const dimensions = await page.evaluate(() => ({
				documentWidth: document.documentElement.scrollWidth,
				viewportWidth: document.documentElement.clientWidth
			}));
			expect(dimensions.documentWidth, `${route} overflows at ${width}px`).toBeLessThanOrEqual(
				dimensions.viewportWidth
			);
			if (route === '/dashboard') {
				const chartSelector = width <= 640 ? '.mobile-chart' : '.desktop-chart';
				const chartLabel = page.locator(`hl-chart-widget svg${chartSelector} .label`).first();
				await expect(chartLabel).toBeVisible();
				const labelHeight = await chartLabel.evaluate((element) => element.getBoundingClientRect().height);
				expect(labelHeight, `chart labels are too small at ${width}px`).toBeGreaterThanOrEqual(11);
			}
		}
	}

	await page.goto('/dashboard');
	const deleteRunCard = activityCard(page, 'Morning run');
	await deleteRunCard.locator('.action-menu > summary').click();
	await deleteRunCard.getByRole('button', { name: 'Delete', exact: true }).click();
	await deleteRunCard.getByRole('button', { name: 'Cancel', exact: true }).click();
	await expect(deleteRunCard.locator('details.action-menu')).toHaveJSProperty('open', false);
	await deleteRunCard.locator('.action-menu > summary').click();
	await deleteRunCard.getByRole('button', { name: 'Delete', exact: true }).click();
	const deleteResponsePromise = page.waitForResponse(
		(response) => response.request().method() === 'POST' && new URL(response.url()).pathname === '/dashboard'
	);
	await deleteRunCard.getByRole('button', { name: 'Sure? Yes' }).click();
	expect((await deleteResponsePromise).status()).toBe(200);
	await expect(activityCard(page, 'Morning run')).toHaveCount(0);
	await capture(page, '11-delete-habit.png', { fullPage: true });

	expect(consoleErrors).toEqual([]);
});

test('log today from a challenge and delete the owner challenge', async ({ page }) => {
	const consoleErrors: string[] = [];
	page.on('console', (message) => {
		if (message.type() === 'error') consoleErrors.push(message.text());
	});
	page.on('pageerror', (error) => consoleErrors.push(error.message));

	const unique = `${Date.now()}-challenge`;
	await page.goto('/onboarding?mode=signup');
	await page.getByLabel('Workspace name').fill('Challenge walkthrough');
	await page.getByLabel('Workspace slug').fill(`challenge-${unique}`);
	await page.getByLabel('Your name').fill('Challenge Demo');
	await page.getByLabel('Email').last().fill(`challenge-${unique}@example.test`);
	await page.locator('input[name="password"]').last().fill('HabitLoop-demo-2026!');
	await page.getByRole('button', { name: 'Create account' }).click();
	await expect(page).toHaveURL(/\/dashboard$/);

	await page.goto('/dashboard');
	await page.getByLabel('Name', { exact: true }).fill('Challenge check-in');
	await page.getByRole('button', { name: 'Add habit' }).click();
	await expect(page.getByRole('heading', { name: 'Challenge check-in', exact: true })).toBeVisible();

	await page.goto('/challenges');
	await page.getByLabel('Name', { exact: true }).fill('Walkthrough challenge');
	await chooseToday(page, 'Start date');
	await chooseToday(page, 'End date');
	await page.locator('#challenge-activity').click();
	await page.getByRole('option', { name: 'Challenge check-in', exact: true }).click();
	await page.getByRole('button', { name: 'Create challenge' }).click();
	const challenge = page.locator('.challenge-item').filter({
		has: page.getByRole('heading', { name: 'Walkthrough challenge', exact: true })
	});
	await expect(challenge).toBeVisible();
	await expect(challenge.getByText('Counts: Challenge check-in')).toBeVisible();

	await challenge.getByRole('button', { name: '✓ Log today' }).click();
	await expect(page.getByText('Logged! Nice work 🎉', { exact: true })).toBeVisible();
	await expect(challenge.getByText('✓ Done today', { exact: true })).toBeVisible();
	await capture(page, '12-challenge-log-today.png', { fullPage: true });

	await challenge.locator('.challenge-menu > summary').click();
	await challenge.getByRole('button', { name: 'Delete challenge', exact: true }).click();
	const deleteResponsePromise = page.waitForResponse(
		(response) => response.request().method() === 'POST' && new URL(response.url()).pathname === '/challenges'
	);
	await challenge.getByRole('button', { name: 'Sure? Yes' }).click();
	expect((await deleteResponsePromise).status()).toBe(200);
	await expect(page.getByRole('heading', { name: 'Walkthrough challenge', exact: true })).toHaveCount(0);
	await capture(page, '13-delete-challenge.png', { fullPage: true });

	expect(consoleErrors).toEqual([]);
});
