import { env } from '$env/dynamic/private';
import { redirect, type RequestEvent } from '@sveltejs/kit';

export interface ProblemDetail {
	type?: string;
	title: string;
	status: number;
	detail?: string;
	instance?: string;
}

export class ApiProblemError extends Error {
	constructor(readonly problem: ProblemDetail) {
		super(problem.detail || problem.title);
		this.name = 'ApiProblemError';
	}
}

type ApiEvent = {
	fetch: RequestEvent['fetch'];
	cookies: Pick<RequestEvent['cookies'], 'get'>;
	request: Pick<RequestEvent['request'], 'headers'>;
};

export function problemFromResponse(response: Response, body: unknown): ProblemDetail {
	if (body && typeof body === 'object' && !Array.isArray(body)) {
		const candidate = body as Record<string, unknown>;
		if (
			typeof candidate.status === 'number' &&
			Number.isInteger(candidate.status) &&
			typeof candidate.title === 'string'
		) {
			return {
				type: typeof candidate.type === 'string' ? candidate.type : undefined,
				title: candidate.title,
				status: candidate.status,
				detail: typeof candidate.detail === 'string' ? candidate.detail : undefined,
				instance: typeof candidate.instance === 'string' ? candidate.instance : undefined
			};
		}
	}

	return {
		title: response.statusText || 'Request failed',
		status: response.status,
		detail: `The request failed with status ${response.status}.`
	};
}

export async function api<T>(
	event: ApiEvent,
	path: string,
	init: RequestInit = {},
	options: { includeAuth?: boolean; redirectOnUnauthorized?: boolean } = {}
): Promise<T | undefined> {
	const headers = new Headers(init.headers);
	const token = event.cookies.get('hl_token');
	const correlationId = event.request.headers.get('X-Correlation-Id') || crypto.randomUUID();

	if (options.includeAuth !== false && token) {
		headers.set('Authorization', `Bearer ${token}`);
	}
	headers.set('X-Correlation-Id', correlationId);

	const baseUrl = (env.API_BASE_URL || 'http://localhost:8080').replace(/\/+$/, '');
	const response = await event.fetch(`${baseUrl}/${path.replace(/^\/+/, '')}`, {
		...init,
		headers
	});

	if (response.status === 401 && options.redirectOnUnauthorized !== false) {
		redirect(303, '/onboarding');
	}

	if (!response.ok) {
		let body: unknown;
		try {
			body = await response.json();
		} catch {
			body = null;
		}
		throw new ApiProblemError(problemFromResponse(response, body));
	}

	if (response.status === 204 || response.body === null) return undefined;

	const body = await response.text();
	if (body.trim().length === 0) return undefined;

	return JSON.parse(body) as T;
}
