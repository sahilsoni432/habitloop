import type { RequestEvent } from '@sveltejs/kit';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const mocks = vi.hoisted(() => ({
	api: vi.fn(),
	decodeSession: vi.fn()
}));

vi.mock('$lib/server/api', () => ({
	api: mocks.api,
	ApiProblemError: class ApiProblemError extends Error {}
}));

vi.mock('$lib/server/session', () => ({
	decodeSession: mocks.decodeSession
}));

import { actions } from './+page.server';

function createRequestEvent(protocol: 'http:' | 'https:') {
	const cookies = {
		set: vi.fn(),
		delete: vi.fn()
	};
	const url = new URL(`${protocol}//habitloop.test/onboarding`);
	const event = {
		cookies,
		url,
		request: new Request(url, {
			method: 'POST',
			body: new URLSearchParams({ email: 'demo@example.com', password: 'password' })
		})
	} as unknown as RequestEvent;

	return { event, cookies };
}

describe('onboarding session cookie security', () => {
	beforeEach(() => {
		vi.clearAllMocks();
		mocks.api.mockResolvedValue({ accessToken: 'session-token', expiresIn: 3600 });
		mocks.decodeSession.mockReturnValue({
			token: 'session-token',
			userId: 'user-1',
			tenantId: 'tenant-1',
			exp: 2000
		});
	});

	it.each([
		{ protocol: 'http:' as const, secure: false },
		{ protocol: 'https:' as const, secure: true }
	])('matches the $protocol request for login and logout cookies', async ({ protocol, secure }) => {
		const { event, cookies } = createRequestEvent(protocol);

		await expect(actions.login!(event)).rejects.toMatchObject({
			status: 303,
			location: '/dashboard'
		});
		expect(cookies.set).toHaveBeenCalledWith(
			'hl_token',
			'session-token',
			expect.objectContaining({ secure })
		);

		await expect(Promise.resolve().then(() => actions.logout!(event))).rejects.toMatchObject({
			status: 303,
			location: '/onboarding'
		});
		expect(cookies.delete).toHaveBeenCalledWith(
			'hl_token',
			expect.objectContaining({ path: '/', secure })
		);
	});
});
