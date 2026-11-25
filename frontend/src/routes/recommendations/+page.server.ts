import { fail, type Actions, type RequestEvent } from '@sveltejs/kit';
import { api, ApiProblemError } from '$lib/server/api';
import { parseFormId } from '$lib/community';
import type { PageServerLoad } from './$types';

interface Activity {
	id: string;
	name: string;
	status: 'ACTIVE' | 'COMPLETED';
	frequency: string;
	daysOfWeek: number[];
	preferredTime: string;
	timezone: string;
}

interface Recommendation {
	id: string;
	activityId: string;
	type: 'TIMING' | 'FREQUENCY';
	proposed: {
		frequency: string;
		daysOfWeek: number[];
		preferredTime: string;
		timezone: string;
	};
	reason: string;
	confidence: number;
	source: string;
	status: 'PENDING' | 'ACCEPTED' | 'DISMISSED';
	createdAt: string;
	decidedAt: string | null;
}

export const load: PageServerLoad = async (event) => {
	await api(event, '/api/recommendations/refresh', { method: 'POST' });
	const [recommendations, activities] = await Promise.all([
		api<Recommendation[]>(event, '/api/recommendations'),
		api<Activity[]>(event, '/api/activities')
	]);
	if (!recommendations || !activities) {
		throw new Error('The recommendation services returned an incomplete response.');
	}
	return { recommendations, activities };
};

function problemMessage(error: ApiProblemError): string {
	return error.problem.detail || error.problem.title;
}

async function decide(
	event: RequestEvent,
	decision: 'accept' | 'dismiss'
) {
	const parsed = parseFormId(await event.request.formData(), 'recommendationId', 'Recommendation ID');
	if (!parsed.ok) return fail(400, { error: parsed.error });
	try {
		await api(
			event,
			`/api/recommendations/${encodeURIComponent(parsed.value)}/${decision}`,
			{ method: 'POST' }
		);
		return { message: decision === 'accept' ? 'Recommendation accepted.' : 'Recommendation dismissed.' };
	} catch (error) {
		if (error instanceof ApiProblemError) {
			return fail(error.problem.status, {
				error:
					error.problem.status === 409
						? 'This recommendation has already been decided. Refresh the page to see its current status.'
						: problemMessage(error)
			});
		}
		throw error;
	}
}

export const actions: Actions = {
	accept: (event) => decide(event, 'accept'),
	dismiss: (event) => decide(event, 'dismiss')
};
