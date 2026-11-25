import { describe, expect, it } from 'vitest';
import { decodeSession } from './session';

function tokenWithPayload(payload: object): string {
	const encoded = btoa(JSON.stringify(payload)).replace(/=/g, '').replace(/\+/g, '-').replace(/\//g, '_');
	return `header.${encoded}.signature`;
}

describe('decodeSession', () => {
	it('reads the tenant and user claims from an unexpired JWT payload', () => {
		const token = tokenWithPayload({ sub: 'user-123', tenant_id: 'tenant-456', exp: 2000 });

		expect(decodeSession(token, 1000)).toEqual({
			token,
			userId: 'user-123',
			tenantId: 'tenant-456',
			exp: 2000
		});
	});

	it('rejects expired, malformed, and incomplete tokens', () => {
		expect(decodeSession(tokenWithPayload({ sub: 'u', tenant_id: 't', exp: 1000 }), 1000)).toBeNull();
		expect(decodeSession('not.a.jwt', 1000)).toBeNull();
		expect(decodeSession(tokenWithPayload({ sub: 'u', exp: 2000 }), 1000)).toBeNull();
	});
});
