import { redirect, type Handle } from '@sveltejs/kit';
import { decodeSession } from '$lib/server/session';

export const handle: Handle = async ({ event, resolve }) => {
	const token = event.cookies.get('hl_token');
	event.locals.session = token ? decodeSession(token) : null;

	if (token && !event.locals.session) {
		event.cookies.delete('hl_token', {
			path: '/',
			secure: event.url.protocol === 'https:'
		});
	}

	const pathname = event.url.pathname;
	const isOnboarding = pathname === '/onboarding' || pathname.startsWith('/onboarding/');
	const isPublicGuide = pathname === '/about';
	const isStaticAsset = pathname.startsWith('/_app/') || pathname === '/favicon.svg';
	const isHealthCheck = pathname === '/healthz';

	if (!isOnboarding && !isPublicGuide && !isStaticAsset && !isHealthCheck && !event.locals.session) {
		redirect(303, '/onboarding');
	}

	return resolve(event);
};
