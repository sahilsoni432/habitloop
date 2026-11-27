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
	await page.screenshot({
		path: path.join(screenshotDirectory, fileName),
		fullPage: options.fullPage,
		mask: options.mask
	});
}

function activityCard(page: import('@playwright/test').Page, name: string) {
	return page.locator('.activity-card').filter({
		has: page.getByRole('heading', { name, exact: true })
	});
}

test('register, build habits, review analytics, and accept a timing recommendation', async ({ page }) => {
	const unique = `${Date.now()}`;
	await page.goto('/onboarding');
	await page.getByLabel('Workspace slug').last().fill(`walkthrough-${unique}`);
	await page.getByLabel('Workspace name').fill('Walkthrough workspace');
	await page.getByLabel('Your name').fill('HabitLoop Demo');
	await page.getByLabel('Email').last().fill(`walkthrough-${unique}@example.test`);
	await page.getByLabel('Password').last().fill('HabitLoop-demo-2026!');
	await page.getByLabel('Timezone').fill('Asia/Kolkata');
	await capture(page, '01-register.png');
	await page.getByRole('button', { name: 'Create account' }).click();
	await expect(page).toHaveURL(/\/dashboard$/);
	await expect(page.getByRole('heading', { name: 'Dashboard' })).toBeVisible();

	const preferredTime = await page.evaluate(() => {
		const preferred = new Date();
		preferred.setHours(preferred.getHours() + 12);
		return `${String(preferred.getHours()).padStart(2, '0')}:${String(preferred.getMinutes()).padStart(2, '0')}`;
	});

	await page.getByLabel('Name', { exact: true }).fill('Morning run');
	await page.getByLabel('Preferred time').fill(preferredTime);
	await page.getByLabel('Timezone').fill('Asia/Kolkata');
	await page.getByRole('button', { name: 'Create activity' }).click();
	await expect(page.getByRole('heading', { name: 'Morning run', exact: true })).toBeVisible();
	await capture(page, '02-create-morning-run.png');

	await page.getByLabel('Name', { exact: true }).fill('Read 20 pages');
	await page.getByLabel('Timezone').fill('Asia/Kolkata');
	await page.getByRole('button', { name: 'Create activity' }).click();
	await expect(page.getByRole('heading', { name: 'Read 20 pages', exact: true })).toBeVisible();
	await capture(page, '03-create-reading.png');

	const readCard = activityCard(page, 'Read 20 pages');
	const runCard = activityCard(page, 'Morning run');
	await readCard.getByRole('button', { name: 'Log MISSED' }).click();
	await expect(page.getByText('Activity marked missed.', { exact: true })).toBeVisible();
	await runCard.getByRole('button', { name: 'Log DONE' }).click();
	await expect(page.getByText('Activity marked done.', { exact: true })).toBeVisible();
	await capture(page, '04-log-activity.png', { fullPage: true });

	await page.getByRole('link', { name: 'Integrations' }).click();
	await expect(page).toHaveURL(/\/integrations$/);
	await expect(page.getByRole('heading', { name: 'Integrations' })).toBeVisible();
	await page.getByLabel('Activity').selectOption({ label: 'Morning run' });
	await page.getByRole('button', { name: 'Link integration' }).click();
	const connection = page.getByRole('listitem').filter({ hasText: 'Morning run' });
	await expect(connection.getByText('Connected')).toBeVisible();
	await capture(page, '05-link-wearable.png', { mask: [page.locator('.key-notice code')] });

	const demoEventButton = connection.getByRole('button', { name: 'Send demo device event' });
	for (let event = 0; event < 3; event += 1) {
		const demoEventResponsePromise = page.waitForResponse(
			(response) => response.request().method() === 'POST' && new URL(response.url()).pathname === '/integrations'
		);
		await demoEventButton.click();
		expect((await demoEventResponsePromise).status()).toBe(200);
	}
	await capture(page, '06-send-demo-events.png', { mask: [page.locator('.key-notice code')] });

	await page.getByRole('link', { name: 'Dashboard' }).click();
	await expect(page).toHaveURL(/\/dashboard$/);
	const chart = page.locator('hl-chart-widget');
	await expect(chart.locator('svg')).toBeVisible();
	await expect(chart.locator('svg rect')).not.toHaveCount(0);
	await expect(page.getByRole('button', { name: 'Log activity' })).toHaveCount(0);
	await capture(page, '07-dashboard-analytics.png', { fullPage: true });

	await expect(async () => {
		await page.goto('/recommendations');
		await expect(page.getByRole('heading', { name: 'TIMING recommendation' })).toBeVisible({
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
	const acceptedSection = page.getByRole('region', { name: 'Accepted' });
	await expect(acceptedSection.getByText('ACCEPTED', { exact: true })).toBeVisible();
	await capture(page, '09-accept-recommendation.png');

	await page.getByRole('link', { name: 'Dashboard' }).click();
	const updatedReadCard = activityCard(page, 'Read 20 pages');
	await updatedReadCard.getByRole('button', { name: 'Complete activity' }).click();
	await expect(page.getByRole('heading', { name: 'Completed activities' })).toBeVisible();
	await expect(page.getByRole('heading', { name: 'Read 20 pages', exact: true })).toBeVisible();
	const completedRead = page.locator('.completed-list li').filter({
		has: page.getByRole('heading', { name: 'Read 20 pages', exact: true })
	});
	await expect(completedRead.getByRole('button', { name: /Log|Complete activity/ })).toHaveCount(0);
	await expect(page.getByRole('button', { name: 'Log activity' })).toHaveCount(0);
	await capture(page, '10-complete-reading.png', { fullPage: true });
});
