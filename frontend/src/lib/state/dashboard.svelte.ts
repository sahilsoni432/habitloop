class DashboardState {
	flashMessages = $state<string[]>([]);
	lastRefreshedAt = $state<Date | null>(null);

	flash(message: string) {
		this.flashMessages = [message];
	}

	clearFlash() {
		this.flashMessages = [];
	}

	markRefreshed(at: Date = new Date()) {
		this.lastRefreshedAt = at;
	}
}

export const dashboardState = new DashboardState();
