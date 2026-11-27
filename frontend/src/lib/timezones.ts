const COMMON_TIMEZONES = [
	'UTC',
	'America/New_York',
	'America/Chicago',
	'America/Denver',
	'America/Los_Angeles',
	'America/Toronto',
	'Europe/London',
	'Europe/Paris',
	'Europe/Berlin',
	'Asia/Kolkata',
	'Asia/Singapore',
	'Asia/Tokyo',
	'Australia/Sydney'
] as const;
const COMMON_TIMEZONE_SET: ReadonlySet<string> = new Set(COMMON_TIMEZONES);

export function timezoneOptions(currentTimezone = 'UTC'): string[] {
	const current = currentTimezone.trim() || 'UTC';
	return COMMON_TIMEZONE_SET.has(current) ? [...COMMON_TIMEZONES] : [...COMMON_TIMEZONES, current];
}
