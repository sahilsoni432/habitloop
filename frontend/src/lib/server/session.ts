export interface Session {
	token: string;
	userId: string;
	tenantId: string;
	exp: number;
}

interface JwtPayload {
	sub?: unknown;
	tenant_id?: unknown;
	exp?: unknown;
}

export function decodeSession(token: string, nowSeconds = Math.floor(Date.now() / 1000)): Session | null {
	const parts = token.split('.');
	if (parts.length !== 3 || !parts[1]) return null;

	try {
		const encoded = parts[1].replace(/-/g, '+').replace(/_/g, '/');
		const padded = encoded.padEnd(Math.ceil(encoded.length / 4) * 4, '=');
		const bytes = Uint8Array.from(atob(padded), (character) => character.charCodeAt(0));
		const payload = JSON.parse(new TextDecoder().decode(bytes)) as JwtPayload;

		if (
			typeof payload.sub !== 'string' ||
			payload.sub.length === 0 ||
			typeof payload.tenant_id !== 'string' ||
			payload.tenant_id.length === 0 ||
			typeof payload.exp !== 'number' ||
			!Number.isFinite(payload.exp) ||
			payload.exp <= nowSeconds
		) {
			return null;
		}

		return { token, userId: payload.sub, tenantId: payload.tenant_id, exp: payload.exp };
	} catch {
		return null;
	}
}
