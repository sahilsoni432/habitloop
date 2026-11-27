const PRESET_DAYS = {
	everyDay: [1, 2, 3, 4, 5, 6, 7],
	weekdays: [1, 2, 3, 4, 5],
	weekends: [6, 7]
} as const;

export const DAY_PRESETS = [
	{ id: 'everyDay', label: 'Every day' },
	{ id: 'weekdays', label: 'Weekdays' },
	{ id: 'weekends', label: 'Weekends' }
] as const;

export type DayPreset = keyof typeof PRESET_DAYS;

export function daysForPreset(preset: DayPreset): number[] {
	return [...PRESET_DAYS[preset]];
}

export function matchesDayPreset(days: readonly number[], preset: DayPreset): boolean {
	const expected = PRESET_DAYS[preset];
	return days.length === expected.length && expected.every((day) => days.includes(day));
}
