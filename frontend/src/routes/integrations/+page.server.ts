import { fail, type Actions } from '@sveltejs/kit';
import { api, ApiProblemError } from '$lib/server/api';
import { parseFormId, parseIntegrationLinkForm } from '$lib/community';
import type { PageServerLoad } from './$types';

interface Activity {
	id: string;
	name: string;
	status: 'ACTIVE' | 'COMPLETED';
}

interface Connection {
	id: string;
	provider: string;
	activityId: string;
	createdAt: string;
	revokedAt: string | null;
}

interface CreatedConnection {
	connection: Connection;
	ingestKey: string;
}

export const load: PageServerLoad = async (event) => {
	const [connections, activities] = await Promise.all([
		api<Connection[]>(event, '/api/integrations/connections'),
		api<Activity[]>(event, '/api/activities')
	]);
	if (!connections || !activities) {
		throw new Error('The integration services returned an incomplete response.');
	}
	return {
		connections,
		activities: activities.filter((activity) => activity.status === 'ACTIVE')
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

export const actions: Actions = {
	link: async (event) => {
		const parsed = parseIntegrationLinkForm(await event.request.formData());
		if (!parsed.ok) return fail(400, { error: parsed.error });
		try {
			const created = await api<CreatedConnection>(event, '/api/integrations/connections', {
				method: 'POST',
				headers: { 'Content-Type': 'application/json' },
				body: JSON.stringify(parsed.value)
			});
			if (!created) throw new Error('The integration service returned an empty connection response.');
			return { message: 'Integration linked.', ingestKey: created.ingestKey };
		} catch (error) {
			if (error instanceof ApiProblemError) {
				return fail(error.problem.status, { error: problemMessage(error) });
			}
			throw error;
		}
	},
	revoke: async (event) => {
		const parsed = parseFormId(await event.request.formData(), 'connectionId', 'Connection ID');
		if (!parsed.ok) return fail(400, { error: parsed.error });
		return withApiAction(
			() =>
				api(
					event,
					`/api/integrations/connections/${encodeURIComponent(parsed.value)}`,
					{ method: 'DELETE' }
				),
			'Integration connection revoked.'
		);
	},
	demoEvent: async (event) => {
		const parsed = parseFormId(await event.request.formData(), 'connectionId', 'Connection ID');
		if (!parsed.ok) return fail(400, { error: parsed.error });
		return withApiAction(
			() =>
				api(
					event,
					`/api/integrations/connections/${encodeURIComponent(parsed.value)}/demo-event`,
					{ method: 'POST' }
				),
			'Demo device event sent.'
		);
	}
};
