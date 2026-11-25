import { fail, type Actions } from '@sveltejs/kit';
import { api, ApiProblemError } from '$lib/server/api';
import {
	parseAcceptInviteForm,
	parseChallengeJoinForm,
	parseCreateChallengeForm,
	parseFormId
} from '$lib/community';
import type { PageServerLoad } from './$types';

interface Activity {
	id: string;
	name: string;
	status: 'ACTIVE' | 'COMPLETED';
}

interface Challenge {
	id: string;
	name: string;
	description: string;
	visibility: 'PUBLIC' | 'PRIVATE';
	startDate: string;
	endDate: string;
}

interface ChallengeProgress {
	challengeId: string;
	members: { userId: string; doneDays: number }[];
}

interface ChallengeWithProgress extends Challenge {
	isMember: boolean;
	participants: number;
	doneDays: number;
}

interface InviteResponse {
	code: string;
	expiresAt: string;
}

export const load: PageServerLoad = async (event) => {
	const [challenges, activities] = await Promise.all([
		api<Challenge[]>(event, '/api/challenges'),
		api<Activity[]>(event, '/api/activities')
	]);
	if (!challenges || !activities) {
		throw new Error('The challenge services returned an incomplete response.');
	}

	const challengeData = await Promise.all(
		challenges.map(async (challenge): Promise<ChallengeWithProgress> => {
			try {
				const progress = await api<ChallengeProgress>(
					event,
					`/api/analytics/challenges/${encodeURIComponent(challenge.id)}/progress`
				);
				if (!progress) throw new Error('The analytics service returned an empty challenge response.');
				return {
					...challenge,
					isMember: true,
					participants: progress.members.length,
					doneDays: progress.members.reduce((total, member) => total + member.doneDays, 0)
				};
			} catch (error) {
				if (error instanceof ApiProblemError && error.problem.status === 404) {
					return { ...challenge, isMember: false, participants: 0, doneDays: 0 };
				}
				throw error;
			}
		})
	);

	return {
		challenges: challengeData,
		activities: activities.filter((activity) => activity.status === 'ACTIVE')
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
	}
};
