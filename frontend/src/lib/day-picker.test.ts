import { describe, expect, it } from 'vitest';
import { daysForPreset, matchesDayPreset } from './day-picker';

describe('day picker presets', () => {
	it('selects all seven days for Every day', () => {
		expect(daysForPreset('everyDay')).toEqual([1, 2, 3, 4, 5, 6, 7]);
	});

	it('selects weekdays and weekends without changing posted day values', () => {
		expect(daysForPreset('weekdays')).toEqual([1, 2, 3, 4, 5]);
		expect(daysForPreset('weekends')).toEqual([6, 7]);
	});

	it('recognizes a preset independent of selection order', () => {
		expect(matchesDayPreset([5, 1, 3, 2, 4], 'weekdays')).toBe(true);
		expect(matchesDayPreset([1, 2, 3, 4, 5, 6], 'weekdays')).toBe(false);
	});
});
