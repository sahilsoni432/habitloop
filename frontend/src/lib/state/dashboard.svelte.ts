class DashboardState {
	lastRefreshedAt = $state<Date | null>(null);

	markRefreshed(at: Date = new Date()) {
		this.lastRefreshedAt = at;
	}
}

export const dashboardState = new DashboardState();
