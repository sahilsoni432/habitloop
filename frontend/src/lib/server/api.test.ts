import { describe, expect, it, vi } from 'vitest';
import { api, ApiProblemError, problemFromResponse } from './api';

describe('ProblemDetail mapping', () => {
	it('preserves RFC 7807 fields returned by the API', () => {
		const response = new Response(null, { status: 422, statusText: 'Unprocessable Entity' });
		const problem = problemFromResponse(response, {
			type: 'https://habitloop.example/problems/validation',
			title: 'Validation failed',
			status: 422,
			detail: 'Email is required.',
			instance: '/api/auth/signup'
		});

		expect(problem).toEqual({
			type: 'https://habitloop.example/problems/validation',
			title: 'Validation failed',
			status: 422,
			detail: 'Email is required.',
			instance: '/api/auth/signup'
		});
	});

	it('creates a useful ProblemDetail when an error body is invalid', () => {
		const problem = problemFromResponse(
			new Response(null, { status: 503, statusText: 'Service Unavailable' }),
			{ message: 'not an RFC 7807 response' }
		);

		expect(problem).toMatchObject({
			title: 'Service Unavailable',
			status: 503,
			detail: 'The request failed with status 503.'
		});
	});

	it('maps API failures and forwards the cookie token and correlation id', async () => {
		let requestHeaders: Headers | undefined;
		const event = {
			cookies: { get: () => 'session-token' },
			request: new Request('http://habitloop.test/dashboard', {
				headers: { 'X-Correlation-Id': 'corr-123' }
			}),
			fetch: async (_input: RequestInfo | URL, init?: RequestInit) => {
				requestHeaders = new Headers(init?.headers);
				return Response.json(
					{ title: 'Validation failed', status: 400, detail: 'Email is required.' },
					{ status: 400 }
				);
			}
		};

		await expect(api(event, '/api/users')).rejects.toMatchObject({
			name: 'ApiProblemError',
			problem: { status: 400, title: 'Validation failed', detail: 'Email is required.' }
		} satisfies Partial<ApiProblemError>);
		expect(requestHeaders?.get('Authorization')).toBe('Bearer session-token');
		expect(requestHeaders?.get('X-Correlation-Id')).toBe('corr-123');
	});

	it('redirects protected API calls to onboarding after a 401', async () => {
		const event = {
			cookies: { get: () => 'expired-token' },
			request: new Request('http://habitloop.test/dashboard'),
			fetch: async () => new Response(null, { status: 401 })
		};

		await expect(api(event, '/api/users')).rejects.toMatchObject({
			status: 303,
			location: '/onboarding'
		});
	});

	it('returns undefined for a 204 response without parsing JSON', async () => {
		const response = new Response(null, { status: 204 });
		const json = vi.spyOn(response, 'json');
		const event = {
			cookies: { get: () => undefined },
			request: new Request('http://habitloop.test/dashboard'),
			fetch: async () => response
		};

		await expect(api<void>(event, '/api/activities/1', { method: 'DELETE' })).resolves.toBeUndefined();
		expect(json).not.toHaveBeenCalled();
	});

	it('returns undefined for an empty successful response without parsing JSON', async () => {
		const response = new Response('', { status: 200 });
		const json = vi.spyOn(response, 'json');
		const event = {
			cookies: { get: () => undefined },
			request: new Request('http://habitloop.test/dashboard'),
			fetch: async () => response
		};

		await expect(api<void>(event, '/api/activities/1', { method: 'DELETE' })).resolves.toBeUndefined();
		expect(json).not.toHaveBeenCalled();
	});
});
