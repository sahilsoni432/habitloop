import { describe, expect, it } from 'vitest';
import {
	confidencePercent,
	formatTime,
	formatSchedule,
	groupRecommendations,
	parseAcceptInviteForm,
	parseCreateChallengeForm,
	parseIntegrationLinkForm
} from './community';

describe('community helpers', () => {
	it('parses valid challenge details and rejects invalid date ranges', () => {
		const formData = new FormData();
		formData.set('name', 'Walk together');
		formData.set('description', 'A week of walks');
		formData.set('visibility', 'PUBLIC');
		formData.set('startDate', '2026-11-25');
		formData.set('endDate', '2026-12-01');
		formData.set('activityId', 'activity-1');
		expect(parseCreateChallengeForm(formData)).toEqual({
			ok: true,
			value: {
				name: 'Walk together',
				description: 'A week of walks',
				visibility: 'PUBLIC',
				startDate: '2026-11-25',
				endDate: '2026-12-01',
				activityId: 'activity-1'
			}
		});

		formData.set('endDate', '2026-02-30');
		expect(parseCreateChallengeForm(formData)).toMatchObject({ ok: false });
	});

	it('requires an activity when accepting an invite', () => {
		const formData = new FormData();
		formData.set('code', 'invite-code');
		expect(parseAcceptInviteForm(formData)).toEqual({
			ok: false,
			error: 'Choose an activity to join with.'
		});
	});

	it('only accepts supported integration providers', () => {
		const formData = new FormData();
		formData.set('provider', 'UNKNOWN');
		formData.set('activityId', 'activity-1');
		expect(parseIntegrationLinkForm(formData)).toMatchObject({ ok: false });
	});

	it('formats times as 24-hour HH:mm', () => {
		expect(formatTime('08:30:45')).toBe('08:30');
		expect(formatTime('23:32')).toBe('23:32');
		expect(formatTime(new Date(2026, 10, 27, 23, 32))).toBe('23:32');
		expect(() => formatTime('25:61:00')).toThrow('Time must be a valid HH:mm or HH:mm:ss value.');
	});

	it('formats schedules and groups recommendations by status', () => {
		expect(
			formatSchedule({
				frequency: 'WEEKLY',
				daysOfWeek: [1, 5],
				preferredTime: '08:30:00',
				timezone: 'UTC'
			})
		).toBe('Monday, Friday at 08:30 (UTC)');
		expect(confidencePercent(0.7)).toBe(70);
		expect(
			groupRecommendations([
				{ id: 'one', status: 'PENDING' as const },
				{ id: 'two', status: 'ACCEPTED' as const }
			])
		).toEqual({
			pending: [{ id: 'one', status: 'PENDING' }],
			accepted: [{ id: 'two', status: 'ACCEPTED' }],
			dismissed: []
		});
	});
});
