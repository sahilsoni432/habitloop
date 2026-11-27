import { error, fail, type Actions, type RequestEvent } from '@sveltejs/kit';
import { api, ApiProblemError } from '$lib/server/api';
import {
	parseCreateActivityForm,
	parseLogForm,
	todayInTimezone,
	todayStateFor,
	zeroTrendDays,
	type ActivityLogState,
	type TrendCount
} from '$lib/dashboard';
import type { PageServerLoad } from './$types';

interface Activity {
	id: string;
	name: string;
	description: string;
	frequency: 'DAILY' | 'WEEKLY' | 'CUSTOM';
	daysOfWeek: number[];
	preferredTime: string;
	timezone: string;
	status: 'ACTIVE' | 'COMPLETED';
}

interface ActivitySummary {
	activityId: string;
	done: number;
	missed: number;
	completionRate: number;
	currentStreak: number;
	longestStreak: number;
}

interface ActivityLog extends ActivityLogState {
	id: string;
}

interface UserProfile {
	timezone: string;
}

type AnalyticsResult<T> = { value: T | undefined; failed: boolean };

async function optionalAnalytics<T>(request: Promise<T | undefined>): Promise<AnalyticsResult<T>> {
	try {
		const value = await request;
		return { value, failed: value === undefined };
	} catch (error) {
		if (
			error instanceof ApiProblemError ||
			error instanceof TypeError ||
			error instanceof SyntaxError
		) {
			return { value: undefined, failed: true };
		}
		throw error;
	}
}

export const load: PageServerLoad = async (event) => {
	const activities = await api<Activity[]>(event, '/api/activities');
	const [summary, profile] = await Promise.all([
		optionalAnalytics(api<ActivitySummary[]>(event, '/api/analytics/summary')),
		api<UserProfile>(event, '/api/users/me')
	]);

	if (!activities || !profile) {
		error(502, 'The dashboard services returned an incomplete response.');
	}

	const timezone = profile.timezone || 'UTC';
	const trendActivityIds = activities
		.filter((activity) => activity.status === 'ACTIVE' || activity.status === 'COMPLETED')
		.map((activity) => activity.id);
	const trendParams = new URLSearchParams({ days: '14' });
	trendActivityIds.forEach((activityId) => trendParams.append('activityId', activityId));
	const trends = trendActivityIds.length
		? await optionalAnalytics(
				api<TrendCount[]>(event, `/api/analytics/trends?${trendParams}`)
			)
		: { value: zeroTrendDays(timezone), failed: false };

	const analyticsFailed = summary.failed || trends.failed;
	const activeActivities = activities.filter((activity) => activity.status === 'ACTIVE');
	const todayStates = Object.fromEntries(
		await Promise.all(
			activeActivities.map(async (activity) => {
				const logs = await api<ActivityLog[]>(
					event,
					`/api/activities/${encodeURIComponent(activity.id)}/logs`
				);
				if (!logs) throw new Error('The activity service returned an empty activity log response.');
				return [activity.id, todayStateFor(logs, todayInTimezone(activity.timezone))] as const;
			})
		)
	);
	const logKeys = Object.fromEntries(
		activeActivities.map((activity) => [
			activity.id,
			{ done: crypto.randomUUID(), missed: crypto.randomUUID() }
		])
	);

	return {
		activities,
		summaries: summary.failed ? [] : (summary.value ?? []),
		trends: trends.failed ? [] : (trends.value ?? []),
		analyticsFailed,
		timezone,
		todayStates,
		logKeys
	};
};

function problemMessage(error: ApiProblemError): string {
	return error.problem.detail || error.problem.title;
}

async function withApiAction(work: () => Promise<unknown>, successMessage: string) {
	try {
		await work();
		return { message: successMessage };
	} catch (error) {
		if (error instanceof ApiProblemError) {
			return fail(error.problem.status, { error: problemMessage(error) });
		}
		throw error;
	}
}

async function logActivity(event: RequestEvent, status: 'DONE' | 'MISSED') {
	const formData = await event.request.formData();
	const parsed = parseLogForm(formData);
	if (!parsed.ok) return fail(400, { error: parsed.error });

	return withApiAction(async () => {
		const activity = await api<Activity>(event, `/api/activities/${encodeURIComponent(parsed.value.activityId)}`);
		if (!activity) throw new Error('The activity service returned an empty activity response.');

		await api(event, `/api/activities/${encodeURIComponent(activity.id)}/logs`, {
			method: 'POST',
			headers: {
				'Content-Type': 'application/json',
				'Idempotency-Key': parsed.value.idempotencyKey
			},
			body: JSON.stringify({
				status,
				loggedFor: todayInTimezone(activity.timezone),
				source: 'UI'
			})
		});
	}, status === 'DONE' ? 'Logged! Nice work 🎉' : "Logged as missed — tomorrow's a fresh start 💪");
}

export const actions: Actions = {
	createActivity: async (event) => {
		const parsed = parseCreateActivityForm(await event.request.formData());
		if (!parsed.ok) return fail(400, { error: parsed.error });

		return withApiAction(
			() =>
				api(event, '/api/activities', {
					method: 'POST',
					headers: { 'Content-Type': 'application/json' },
					body: JSON.stringify(parsed.value)
				}),
			'Activity created.'
		);
	},
	logDone: (event) => logActivity(event, 'DONE'),
	logMissed: (event) => logActivity(event, 'MISSED'),
	complete: async (event) => {
		const activityId = (await event.request.formData()).get('activityId');
		if (typeof activityId !== 'string' || !activityId.trim()) {
			return fail(400, { error: 'Activity ID is missing.' });
		}
		return withApiAction(
			() => api(event, `/api/activities/${encodeURIComponent(activityId.trim())}/complete`, { method: 'POST' }),
			'Activity completed.'
		);
	},
	delete: async (event) => {
		const activityId = (await event.request.formData()).get('activityId');
		if (typeof activityId !== 'string' || !activityId.trim()) {
			return fail(400, { error: 'Activity ID is missing.' });
		}
		return withApiAction(
			() => api(event, `/api/activities/${encodeURIComponent(activityId.trim())}`, { method: 'DELETE' }),
			'Activity deleted.'
		);
	}
};
