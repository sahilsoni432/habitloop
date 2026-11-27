import type { ChartDatum } from './wc/hl-chart-widget';

export interface CreateActivityPayload {
	name: string;
	description: string;
	frequency: 'DAILY' | 'WEEKLY' | 'CUSTOM';
	daysOfWeek: number[];
	preferredTime: string;
	timezone: string;
}

export interface LogFormValues {
	activityId: string;
	idempotencyKey: string;
}

export type FormParseResult<T> = { ok: true; value: T } | { ok: false; error: string };

function readText(formData: FormData, key: string): string {
	const value = formData.get(key);
	return typeof value === 'string' ? value.trim() : '';
}

export function parseCreateActivityForm(formData: FormData): FormParseResult<CreateActivityPayload> {
	const name = readText(formData, 'name');
	const description = readText(formData, 'description');
	const frequency = readText(formData, 'frequency');
	const preferredTime = readText(formData, 'preferredTime');
	const timezone = readText(formData, 'timezone');
	const daysOfWeek = formData.getAll('daysOfWeek').map((value) => Number(value));

	if (!name) return { ok: false, error: 'Activity name is required.' };
	if (!['DAILY', 'WEEKLY', 'CUSTOM'].includes(frequency)) {
		return { ok: false, error: 'Choose a valid activity frequency.' };
	}
	if (
		daysOfWeek.some((day) => !Number.isInteger(day) || day < 1 || day > 7) ||
		new Set(daysOfWeek).size !== daysOfWeek.length
	) {
		return { ok: false, error: 'Choose valid, unique days of the week.' };
	}
	if (frequency !== 'DAILY' && daysOfWeek.length === 0) {
		return { ok: false, error: 'Choose at least one day for this schedule.' };
	}
	if (!/^\d{2}:\d{2}$/.test(preferredTime)) {
		return { ok: false, error: 'Enter a preferred time.' };
	}
	if (!timezone) return { ok: false, error: 'Timezone is required.' };

	return {
		ok: true,
		value: {
			name,
			description,
			frequency: frequency as CreateActivityPayload['frequency'],
			daysOfWeek,
			preferredTime,
			timezone
		}
	};
}

export function parseLogForm(formData: FormData): FormParseResult<LogFormValues> {
	const activityId = readText(formData, 'activityId');
	const idempotencyKey = readText(formData, 'idempotencyKey');

	if (!activityId) return { ok: false, error: 'Activity ID is missing.' };
	if (!idempotencyKey) return { ok: false, error: 'Log request key is missing. Refresh and try again.' };
	return { ok: true, value: { activityId, idempotencyKey } };
}

export function todayInTimezone(timezone: string, instant: Date = new Date()): string {
	const parts = new Intl.DateTimeFormat('en', {
		timeZone: timezone,
		year: 'numeric',
		month: '2-digit',
		day: '2-digit'
	}).formatToParts(instant);
	const part = (type: Intl.DateTimeFormatPartTypes) => parts.find((item) => item.type === type)?.value;
	const year = part('year');
	const month = part('month');
	const day = part('day');

	if (!year || !month || !day) throw new Error('Unable to determine the local date for this timezone.');
	return `${year}-${month}-${day}`;
}

export interface TrendCount {
	date: string;
	done: number;
	missed: number;
}

export interface DashboardKpis {
	activeHabits: number;
	doneToday: number;
	doneTarget: number;
	bestCurrentStreak: number;
	fourteenDayCompletionPercent: number;
}

export type TodayState = 'DONE' | 'MISSED' | null;

export interface ActivityLogState {
	loggedFor: string;
	status: 'DONE' | 'MISSED';
}

export function todayStateFor(logs: ActivityLogState[], today: string): TodayState {
	for (let index = logs.length - 1; index >= 0; index -= 1) {
		if (logs[index]?.loggedFor === today) return logs[index]?.status ?? null;
	}
	return null;
}

export function dashboardKpis(
	activities: { id: string; status: 'ACTIVE' | 'COMPLETED' }[],
	summaries: { activityId: string; currentStreak: number }[],
	trends: TrendCount[],
	todayStates: Record<string, TodayState>
): DashboardKpis {
	const activeIds = new Set(activities.filter((activity) => activity.status === 'ACTIVE').map(({ id }) => id));
	const done = trends.reduce((total, trend) => total + trend.done, 0);
	const logged = done + trends.reduce((total, trend) => total + trend.missed, 0);

	return {
		activeHabits: activeIds.size,
		doneToday: [...activeIds].filter((activityId) => todayStates[activityId] === 'DONE').length,
		doneTarget: activeIds.size,
		bestCurrentStreak: Math.max(
			0,
			...summaries
				.filter((summary) => activeIds.has(summary.activityId))
				.map((summary) => summary.currentStreak)
		),
		fourteenDayCompletionPercent: logged === 0 ? 0 : Math.round((done / logged) * 100)
	};
}

export function zeroTrendDays(timezone: string, instant: Date = new Date()): TrendCount[] {
	const today = todayInTimezone(timezone, instant);
	const [year, month, day] = today.split('-').map(Number);
	return Array.from({ length: 14 }, (_, index) => {
		const date = new Date(Date.UTC(year, month - 1, day - 13 + index)).toISOString().slice(0, 10);
		return { date, done: 0, missed: 0 };
	});
}

export function toChartData(trends: TrendCount[]): ChartDatum[] {
	return [...trends]
		.sort((left, right) => left.date.localeCompare(right.date))
		.map(({ date, done }) => {
			const [year, month, day] = date.split('-').map(Number);
			const dateValue = new Date(Date.UTC(year, month - 1, day));
			const weekday = new Intl.DateTimeFormat('en', { weekday: 'short', timeZone: 'UTC' })
				.format(dateValue)
				.slice(0, 1);
			return { label: `${weekday} ${day}`, value: done };
		});
}
