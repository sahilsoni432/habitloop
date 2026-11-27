import { afterEach, describe, expect, it } from 'vitest';
import './register';
import { HlActivitySummary } from './hl-activity-summary';
import { HlChallengeCard } from './hl-challenge-card';
import { HlPartnerTile } from './hl-partner-tile';
import { HlChartWidget } from './hl-chart-widget';

afterEach(() => {
	document.body.replaceChildren();
});

describe('HabitLoop web components', () => {
	it('renders an activity summary without page-level action controls', async () => {
		const element = new HlActivitySummary();
		element.heading = 'Morning routine';
		element.completed = 2;
		element.target = 3;
		document.body.append(element);
		await element.updateComplete;

		expect(element.shadowRoot?.textContent).toContain('Morning routine');
		expect(element.shadowRoot?.querySelector('button')).toBeNull();
	});

	it('renders a challenge card and emits its challenge id', async () => {
		const element = new HlChallengeCard();
		element.challengeId = 'challenge-1';
		element.title = 'Daily walks';
		document.body.append(element);
		await element.updateComplete;

		const joined = new Promise<CustomEvent>((resolve) =>
			element.addEventListener('challenge-join', (event) => resolve(event as CustomEvent), { once: true })
		);
		element.shadowRoot?.querySelector('button')?.click();

		expect(element.shadowRoot?.textContent).toContain('Daily walks');
		expect((await joined).detail).toEqual({ challengeId: 'challenge-1' });
	});

	it('renders a partner tile and emits its partner id', async () => {
		const element = new HlPartnerTile();
		element.partnerId = 'partner-1';
		element.name = 'Fit Tracker';
		document.body.append(element);
		await element.updateComplete;

		const connected = new Promise<CustomEvent>((resolve) =>
			element.addEventListener('partner-connect', (event) => resolve(event as CustomEvent), { once: true })
		);
		element.shadowRoot?.querySelector('button')?.click();

		expect(element.shadowRoot?.textContent).toContain('Fit Tracker');
		expect((await connected).detail).toEqual({ partnerId: 'partner-1' });
	});

	it('renders an SVG chart and emits the selected datum', async () => {
		const element = new HlChartWidget();
		element.data = [{ label: 'Mon', value: 3 }];
		document.body.append(element);
		await element.updateComplete;

		const selected = new Promise<CustomEvent>((resolve) =>
			element.addEventListener('chart-select', (event) => resolve(event as CustomEvent), { once: true })
		);
		element.shadowRoot?.querySelector('g')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));

		expect(element.shadowRoot?.querySelector('svg')).not.toBeNull();
		expect(element.shadowRoot?.querySelector('svg')?.getAttribute('aria-label')).toBe('Activity trends');
		expect(element.shadowRoot?.querySelector('svg title')?.textContent).toBe('Activity trends');
		expect(Array.from(element.shadowRoot?.querySelectorAll('text') ?? []).map((text) => text.textContent))
			.toEqual(['3', 'Today', 'Mon', '3', 'Today', 'Mon']);
		const bars = Array.from(element.shadowRoot?.querySelectorAll('rect') ?? []);
		expect(bars.length).toBeGreaterThan(0);
		expect(bars.every((bar) => bar.namespaceURI === 'http://www.w3.org/2000/svg')).toBe(true);
		expect((await selected).detail).toEqual({ label: 'Mon', value: 3 });
	});
});
