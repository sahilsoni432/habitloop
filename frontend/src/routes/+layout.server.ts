import type { LayoutServerLoad } from './$types';
import { api, ApiProblemError } from '$lib/server/api';

interface UserProfile {
	displayName?: string;
	email?: string;
	timezone?: string;
}

async function loadProfile(event: Parameters<LayoutServerLoad>[0]): Promise<UserProfile | null> {
	try {
		const profile = await api<UserProfile>(event, '/api/users/me', {}, { redirectOnUnauthorized: false });
		return profile
			? {
					displayName: typeof profile.displayName === 'string' ? profile.displayName : undefined,
					email: typeof profile.email === 'string' ? profile.email : undefined,
					timezone: typeof profile.timezone === 'string' ? profile.timezone : undefined
				}
			: null;
	} catch (error) {
		if (error instanceof ApiProblemError || error instanceof TypeError || error instanceof SyntaxError) {
			return null;
		}
		throw error;
	}
}

export const load: LayoutServerLoad = async (event) => {
	const { locals } = event;
	const session = locals.session
		? {
				userId: locals.session.userId,
				tenantId: locals.session.tenantId,
				exp: locals.session.exp
			}
		: null;

	return {
		session,
		profile: session ? await loadProfile(event) : null
	};
};
