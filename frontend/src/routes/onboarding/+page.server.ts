import { fail, redirect, type Actions, type RequestEvent } from '@sveltejs/kit';
import { api, ApiProblemError } from '$lib/server/api';
import { decodeSession } from '$lib/server/session';
import type { PageServerLoad } from './$types';

interface TokenResponse {
	accessToken: string;
	expiresIn: number;
}

export const load: PageServerLoad = ({ locals }) => {
	if (locals.session) redirect(303, '/dashboard');
	return {};
};

function readText(formData: FormData, key: string, trim = true): string {
	const value = formData.get(key);
	return typeof value === 'string' ? (trim ? value.trim() : value) : '';
}

function problemMessage(error: unknown): string {
	if (error instanceof ApiProblemError) {
		return error.problem.detail || error.problem.title;
	}
	throw error;
}

async function authenticate(event: RequestEvent, action: 'login' | 'signup') {
	const formData = await event.request.formData();
	const payload =
		action === 'signup'
			? {
					tenantSlug: readText(formData, 'tenantSlug'),
					tenantName: readText(formData, 'tenantName'),
					email: readText(formData, 'email'),
					password: readText(formData, 'password', false),
					displayName: readText(formData, 'displayName'),
					timezone: readText(formData, 'timezone') || 'UTC'
				}
			: {
					tenantSlug: readText(formData, 'tenantSlug'),
					email: readText(formData, 'email'),
					password: readText(formData, 'password', false)
				};

	try {
		const result = await api<TokenResponse>(
			event,
			`/api/auth/${action}`,
			{
				method: 'POST',
				headers: { 'Content-Type': 'application/json' },
				body: JSON.stringify(payload)
			},
			{ includeAuth: false, redirectOnUnauthorized: false }
		);

		if (!result || typeof result.accessToken !== 'string' || !decodeSession(result.accessToken)) {
			return fail(502, { error: 'The authentication service returned an invalid session.' });
		}

		event.cookies.set('hl_token', result.accessToken, {
			httpOnly: true,
			sameSite: 'lax',
			secure: event.url.protocol === 'https:',
			path: '/',
			maxAge: 3600
		});
	} catch (error) {
		if (error instanceof ApiProblemError) {
			return fail(error.problem.status, { error: problemMessage(error) });
		}
		throw error;
	}

	redirect(303, '/dashboard');
}

export const actions: Actions = {
	signup: (event) => authenticate(event, 'signup'),
	login: (event) => authenticate(event, 'login'),
	logout: (event) => {
		event.cookies.delete('hl_token', {
			path: '/',
			secure: event.url.protocol === 'https:'
		});
		redirect(303, '/onboarding');
	}
};
