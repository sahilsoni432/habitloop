export interface PublicSession {
	userId: string;
	tenantId: string;
	exp: number;
}

class SessionState {
	session = $state<PublicSession | null>(null);

	set(session: PublicSession | null) {
		this.session = session;
	}
}

export const sessionState = new SessionState();
