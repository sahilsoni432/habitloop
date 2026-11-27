import { describe, expect, it } from 'vitest';
import { timezoneOptions } from './timezones';

describe('timezone options', () => {
	it('includes common IANA zones and the current profile timezone', () => {
		const options = timezoneOptions('Pacific/Auckland');
		expect(options).toContain('UTC');
		expect(options).toContain('America/Los_Angeles');
		expect(options).toContain('Pacific/Auckland');
	});

	it('does not duplicate a current timezone already in the common list', () => {
		const options = timezoneOptions('Asia/Kolkata');
		expect(options.filter((timezone) => timezone === 'Asia/Kolkata')).toHaveLength(1);
	});

	it('falls back to UTC for an empty current timezone', () => {
		expect(timezoneOptions('')[0]).toBe('UTC');
	});
});
