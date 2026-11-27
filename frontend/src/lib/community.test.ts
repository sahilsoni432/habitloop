import { describe, expect, it } from 'vitest';
import {
	confidencePercent,
	formatTime,
	formatSchedule,
	groupRecommendations,
	parseAcceptInviteForm,
	parseCreateChallengeForm,
	parseIntegrationLinkForm,
	assembleChallenge,
	pluralizeCount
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

	it('keeps challenge assembly available when analytics progress returns 404', async () => {
		const challenge = await assembleChallenge({
			challenge: { id: 'challenge-1', ownerId: 'owner-1' },
			userId: 'member-1',
			activities: [{ id: 'activity-1', name: 'Walk', timezone: 'UTC' }],
			loadParticipants: async () => [{ userId: 'member-1', activityId: 'activity-1' }],
			loadProgress: async () => {
				const error = Object.assign(new Error('Analytics resource not found'), {
					name: 'ApiProblemError'
				});
				throw error;
			},
			loadActivityLogs: async () => [{ loggedFor: '2026-11-28', status: 'DONE' }],
			todayForTimezone: () => '2026-11-28'
		});

		expect(challenge).toMatchObject({
			isMember: true,
			participants: 1,
			doneDays: 0,
			myDoneDays: 0,
			memberActivityMissing: false,
			doneToday: true
		});
	});

	it('marks a member activity missing when it is no longer returned', async () => {
		let activityLogsRequested = false;
		const challenge = await assembleChallenge({
			challenge: { id: 'challenge-1', ownerId: 'owner-1' },
			userId: 'member-1',
			activities: [],
			loadParticipants: async () => [{ userId: 'member-1', activityId: 'deleted-activity' }],
			loadProgress: async () => ({ members: [] }),
			loadActivityLogs: async () => {
				activityLogsRequested = true;
				return [];
			},
			todayForTimezone: () => '2026-11-28'
		});

		expect(challenge).toMatchObject({
			isMember: true,
			memberActivityId: 'deleted-activity',
			memberActivityMissing: true,
			memberActivityName: null,
			doneToday: false
		});
		expect(activityLogsRequested).toBe(false);
	});

	it('defaults challenge today state when activity logs cannot be reached', async () => {
		const challenge = await assembleChallenge({
			challenge: { id: 'challenge-1', ownerId: 'owner-1' },
			userId: 'member-1',
			activities: [{ id: 'activity-1', name: 'Walk', timezone: 'UTC' }],
			loadParticipants: async () => [{ userId: 'member-1', activityId: 'activity-1' }],
			loadProgress: async () => ({ members: [] }),
			loadActivityLogs: async () => {
				throw new TypeError('Network unavailable');
			},
			todayForTimezone: () => '2026-11-28'
		});

		expect(challenge.doneToday).toBe(false);
	});

	it('uses singular labels for one challenge and one participant', () => {
		expect(pluralizeCount(1, 'challenge')).toBe('1 challenge');
		expect(pluralizeCount(1, 'participant')).toBe('1 participant');
		expect(pluralizeCount(2, 'participant')).toBe('2 participants');
	});
});
