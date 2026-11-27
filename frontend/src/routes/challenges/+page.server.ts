import { fail, type Actions } from '@sveltejs/kit';
import { api, ApiProblemError } from '$lib/server/api';
import {
	assembleChallenge,
	parseAcceptInviteForm,
	parseChallengeJoinForm,
	parseCreateChallengeForm,
	parseFormId
} from '$lib/community';
import { todayInTimezone, type ActivityLogState } from '$lib/dashboard';
import type { PageServerLoad } from './$types';

interface Activity {
	id: string;
	name: string;
	status: 'ACTIVE' | 'COMPLETED';
	timezone: string;
}

interface ChallengeParticipant {
	userId: string;
	activityId: string;
}

interface Challenge {
	id: string;
	ownerId: string;
	name: string;
	description: string;
	visibility: 'PUBLIC' | 'PRIVATE';
	startDate: string;
	endDate: string;
}

interface InviteResponse {
	code: string;
	expiresAt: string;
}

export const load: PageServerLoad = async (event) => {
	const parent = await event.parent();
	const [challenges, activities] = await Promise.all([
		api<Challenge[]>(event, '/api/challenges'),
		api<Activity[]>(event, '/api/activities')
	]);
	if (!challenges || !activities) {
		throw new Error('The challenge services returned an incomplete response.');
	}

	const userId = event.locals.session?.userId;
	const today = todayInTimezone(parent.profile?.timezone || 'UTC');
	const challengeData = await Promise.all(challenges.map((challenge) =>
		assembleChallenge({
			challenge,
			userId,
			activities,
			loadParticipants: (id) =>
				api<{ userId: string; activityId: string }[]>(
					event,
					`/api/challenges/${encodeURIComponent(id)}/participants`
				),
			loadProgress: (id) =>
				api<{ members: { userId: string; doneDays: number }[] }>(
					event,
					`/api/analytics/challenges/${encodeURIComponent(id)}/progress`
				),
			loadActivityLogs: (activityId) =>
				api<ActivityLogState[]>(event, `/api/activities/${encodeURIComponent(activityId)}/logs`),
			todayForTimezone: todayInTimezone
		})
	));

	return {
		challenges: challengeData,
		activities: activities.filter((activity) => activity.status === 'ACTIVE'),
		today,
		logKeys: Object.fromEntries(challenges.map((challenge) => [challenge.id, crypto.randomUUID()]))
	};
};

function problemMessage(error: ApiProblemError): string {
	return error.problem.detail || error.problem.title;
}

async function withApiAction(
	work: () => Promise<unknown>,
	successMessage: string,
	statusMessages: Record<number, string> = {}
) {
	try {
		await work();
		return { message: successMessage };
	} catch (error) {
		if (error instanceof ApiProblemError) {
			return fail(error.problem.status, {
				error: statusMessages[error.problem.status] || problemMessage(error)
			});
		}
		throw error;
	}
}

export const actions: Actions = {
	create: async (event) => {
		const parsed = parseCreateChallengeForm(await event.request.formData());
		if (!parsed.ok) return fail(400, { error: parsed.error });
		return withApiAction(
			() =>
				api(event, '/api/challenges', {
					method: 'POST',
					headers: { 'Content-Type': 'application/json' },
					body: JSON.stringify(parsed.value)
				}),
			'Challenge created.'
		);
	},
	join: async (event) => {
		const parsed = parseChallengeJoinForm(await event.request.formData());
		if (!parsed.ok) return fail(400, { error: parsed.error });
		return withApiAction(
			() =>
				api(event, `/api/challenges/${encodeURIComponent(parsed.value.challengeId)}/join`, {
					method: 'POST',
					headers: { 'Content-Type': 'application/json' },
					body: JSON.stringify({ activityId: parsed.value.activityId })
				}),
			'Challenge joined.'
		);
	},
	createInvite: async (event) => {
		const parsed = parseFormId(await event.request.formData(), 'challengeId', 'Challenge ID');
		if (!parsed.ok) return fail(400, { error: parsed.error });
		try {
			const invite = await api<InviteResponse>(
				event,
				`/api/challenges/${encodeURIComponent(parsed.value)}/invites`,
				{ method: 'POST' }
			);
			if (!invite) throw new Error('The challenge service returned an empty invite response.');
			return {
				message: 'Invite created.',
				challengeId: parsed.value,
				inviteCode: invite.code,
				expiresAt: invite.expiresAt
			};
		} catch (error) {
			if (error instanceof ApiProblemError) {
				return fail(error.problem.status, { error: problemMessage(error) });
			}
			throw error;
		}
	},
	acceptInvite: async (event) => {
		const parsed = parseAcceptInviteForm(await event.request.formData());
		if (!parsed.ok) return fail(400, { error: parsed.error });
		return withApiAction(
			() =>
				api(event, `/api/challenges/invites/${encodeURIComponent(parsed.value.code)}/accept`, {
					method: 'POST',
					headers: { 'Content-Type': 'application/json' },
					body: JSON.stringify({ activityId: parsed.value.activityId })
				}),
			'Invite accepted.',
			{ 410: 'Invite expired. Ask the challenge owner for a new invite.' }
		);
	},
	leave: async (event) => {
		const parsed = parseFormId(await event.request.formData(), 'challengeId', 'Challenge ID');
		if (!parsed.ok) return fail(400, { error: parsed.error });
		return withApiAction(
			() =>
				api(
					event,
					`/api/challenges/${encodeURIComponent(parsed.value)}/participants/me`,
					{ method: 'DELETE' }
				),
			'You left the challenge.'
		);
	},
	deleteChallenge: async (event) => {
		const parsed = parseFormId(await event.request.formData(), 'challengeId', 'Challenge ID');
		if (!parsed.ok) return fail(400, { error: parsed.error });
		return withApiAction(
			() =>
				api(event, `/api/challenges/${encodeURIComponent(parsed.value)}`, { method: 'DELETE' }),
			'Challenge deleted.'
		);
	},
	logToday: async (event) => {
		const formData = await event.request.formData();
		const challengeId = parseFormId(formData, 'challengeId', 'Challenge ID');
		const activityId = parseFormId(formData, 'activityId', 'Activity ID');
		const idempotencyKey = parseFormId(formData, 'idempotencyKey', 'Log request key');
		if (!challengeId.ok) return fail(400, { error: challengeId.error });
		if (!activityId.ok) return fail(400, { error: activityId.error });
		if (!idempotencyKey.ok) return fail(400, { error: idempotencyKey.error });
		const userId = event.locals.session?.userId;
		if (!userId) return fail(401, { error: 'Sign in again before logging challenge progress.' });

		return withApiAction(async () => {
			const participants = await api<ChallengeParticipant[]>(
				event,
				`/api/challenges/${encodeURIComponent(challengeId.value)}/participants`
			);
			if (!participants) throw new Error('The challenge service returned an empty participant response.');
			const ownParticipant = participants.find((participant) => participant.userId === userId);
			if (!ownParticipant || ownParticipant.activityId !== activityId.value) {
				throw new ApiProblemError({
					title: 'Challenge membership changed',
					status: 404,
					detail: 'Your linked habit is no longer part of this challenge. Refresh and try again.'
				});
			}
			const activity = await api<Activity>(
				event,
				`/api/activities/${encodeURIComponent(activityId.value)}`
			);
			if (!activity) throw new Error('The activity service returned an empty activity response.');
			await api(event, `/api/activities/${encodeURIComponent(activity.id)}/logs`, {
				method: 'POST',
				headers: {
					'Content-Type': 'application/json',
					'Idempotency-Key': idempotencyKey.value
				},
				body: JSON.stringify({
					status: 'DONE',
					loggedFor: todayInTimezone(activity.timezone),
					source: 'UI'
				})
			});
		}, 'Logged! Nice work 🎉');
	}
};
