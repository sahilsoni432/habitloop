import type { LayoutServerLoad } from './$types';

export const load: LayoutServerLoad = ({ locals }) => ({
	session: locals.session
		? {
				userId: locals.session.userId,
				tenantId: locals.session.tenantId,
				exp: locals.session.exp
			}
		: null
});
