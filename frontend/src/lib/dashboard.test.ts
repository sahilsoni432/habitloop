import { describe, expect, it } from 'vitest';
import {
	parseCreateActivityForm,
	parseLogForm,
	toChartData,
	todayInTimezone,
	zeroTrendDays
} from './dashboard';

describe('dashboard helpers', () => {
	it('parses create-activity fields and selected weekdays', () => {
		const formData = new FormData();
		formData.set('name', ' Read ');
		formData.set('description', ' Daily notes ');
		formData.set('frequency', 'CUSTOM');
		formData.append('daysOfWeek', '1');
		formData.append('daysOfWeek', '5');
		formData.set('preferredTime', '08:30');
		formData.set('timezone', 'America/Los_Angeles');

		expect(parseCreateActivityForm(formData)).toEqual({
			ok: true,
			value: {
				name: 'Read',
				description: 'Daily notes',
				frequency: 'CUSTOM',
				daysOfWeek: [1, 5],
				preferredTime: '08:30',
				timezone: 'America/Los_Angeles'
			}
		});
	});

	it('rejects schedules without days when days are required', () => {
		const formData = new FormData();
		formData.set('name', 'Read');
		formData.set('frequency', 'WEEKLY');
		formData.set('preferredTime', '08:30');
		formData.set('timezone', 'UTC');

		expect(parseCreateActivityForm(formData)).toEqual({
			ok: false,
			error: 'Choose at least one day for this schedule.'
		});
	});

	it('keeps the submitted idempotency key with the activity identifier', () => {
		const formData = new FormData();
		formData.set('activityId', 'activity-1');
		formData.set('idempotencyKey', 'key-1');
		expect(parseLogForm(formData)).toEqual({
			ok: true,
			value: { activityId: 'activity-1', idempotencyKey: 'key-1' }
		});
	});

	it('uses the activity timezone when finding today across UTC boundaries', () => {
		const instant = new Date('2024-01-01T01:00:00.000Z');
		expect(todayInTimezone('America/Los_Angeles', instant)).toBe('2023-12-31');
		expect(todayInTimezone('Asia/Tokyo', instant)).toBe('2024-01-01');
	});

	it('orders trend counts chronologically and charts DONE counts', () => {
		expect(
			toChartData([
				{ date: '2024-03-02', done: 3, missed: 1 },
				{ date: '2024-03-01', done: 2, missed: 0 }
			])
		).toEqual([
			{ label: '1 Mar', value: 2 },
			{ label: '2 Mar', value: 3 }
		]);
	});

	it('creates fourteen zero trend days ending at today in the profile timezone', () => {
		expect(zeroTrendDays('America/Los_Angeles', new Date('2024-01-01T01:00:00.000Z'))).toEqual(
			Array.from({ length: 14 }, (_, index) => ({
				date: new Date(Date.UTC(2023, 11, 18 + index)).toISOString().slice(0, 10),
				done: 0,
				missed: 0
			}))
		);
	});
});
