import { describe, expect, it } from 'vitest';
import { challengeStatus } from './community';

describe('challengeStatus', () => {
	it('reports an upcoming challenge and inclusive duration', () => {
		expect(challengeStatus('2026-11-29', '2026-12-05', '2026-11-27')).toEqual({
			status: 'UPCOMING',
			daysUntilStart: 2,
			daysLeft: 7,
			totalDays: 7
		});
	});

	it('counts today as a remaining day for an active challenge', () => {
		expect(challengeStatus('2026-11-20', '2026-11-27', '2026-11-27')).toEqual({
			status: 'ACTIVE',
			daysUntilStart: 0,
			daysLeft: 1,
			totalDays: 8
		});
	});

	it('reports finished challenges with no days remaining', () => {
		expect(challengeStatus('2026-11-01', '2026-11-10', '2026-11-27')).toEqual({
			status: 'FINISHED',
			daysUntilStart: 0,
			daysLeft: 0,
			totalDays: 10
		});
	});
});
