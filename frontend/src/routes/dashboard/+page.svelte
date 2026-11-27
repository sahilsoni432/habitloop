<script lang="ts">
	import { invalidateAll } from '$app/navigation';
	import { enhance } from '$app/forms';
	import type { SubmitFunction } from '@sveltejs/kit';
	import type { PageProps } from './$types';
	import { toChartData } from '$lib/dashboard';
	import { formatTime } from '$lib/community';
	import { dashboardState } from '$lib/state/dashboard.svelte';
	import type { ChartDatum } from '$lib/wc/hl-chart-widget';

	let { data, form }: PageProps = $props();
	const weekdays = [
		{ value: 1, label: 'Monday' },
		{ value: 2, label: 'Tuesday' },
		{ value: 3, label: 'Wednesday' },
		{ value: 4, label: 'Thursday' },
		{ value: 5, label: 'Friday' },
		{ value: 6, label: 'Saturday' },
		{ value: 7, label: 'Sunday' }
	];
	const chartData: ChartDatum[] = $derived(toChartData(data.trends));
	const activeActivities = $derived(data.activities.filter((activity) => activity.status === 'ACTIVE'));
	const completedActivities = $derived(data.activities.filter((activity) => activity.status === 'COMPLETED'));

	const enhanceDashboard: SubmitFunction = () => async ({ result, update }) => {
		await update();
		if (result.type === 'success' && result.data) {
			const message = result.data.message;
			if (typeof message === 'string') dashboardState.flash(message);
		}
	};

	function summaryFor(activityId: string) {
		return data.summaries.find((summary) => summary.activityId === activityId) ?? {
			activityId,
			done: 0,
			missed: 0,
			completionRate: 0,
			currentStreak: 0,
			longestStreak: 0
		};
	}

	function scheduleFor(activity: (typeof data.activities)[number]): string {
		const days = activity.daysOfWeek
			.map((day) => weekdays.find((weekday) => weekday.value === day)?.label)
			.filter((day): day is string => Boolean(day));
		const frequency = activity.frequency.toLowerCase();
		const daysText = activity.frequency === 'DAILY' ? 'Every day' : days.join(', ');
		return `${daysText || frequency} at ${formatTime(activity.preferredTime)} (${activity.timezone})`;
	}

	$effect(() => {
		data.activities;
		dashboardState.markRefreshed();
		const interval = setInterval(() => {
			if (!document.hidden) void invalidateAll();
		}, 10_000);
		return () => clearInterval(interval);
	});
</script>

<svelte:head>
	<title>Dashboard | HabitLoop</title>
</svelte:head>

<h1>Dashboard</h1>
<p>Your habit progress at a glance.</p>

{#if dashboardState.flashMessages.length > 0}
	<p class="notice" role="status" aria-live="polite">{dashboardState.flashMessages[0]}</p>
{/if}
{#if form?.error}
	<p class="error" role="alert">{form.error}</p>
{/if}
{#if data.analyticsFailed}
	<p class="notice" role="status">Analytics are temporarily unavailable. Activity actions are still available.</p>
{/if}
{#if dashboardState.lastRefreshedAt}
	<p class="refreshed">Last refreshed: {formatTime(dashboardState.lastRefreshedAt)}</p>
{/if}

<section class="create-activity" aria-labelledby="create-heading">
	<h2 id="create-heading">Create an activity</h2>
	<form method="POST" action="?/createActivity" use:enhance={enhanceDashboard}>
		<label for="activity-name">Name</label>
		<input id="activity-name" name="name" maxlength="120" required />

		<label for="activity-description">Description</label>
		<textarea id="activity-description" name="description" maxlength="1000"></textarea>

		<label for="activity-frequency">Frequency</label>
		<select id="activity-frequency" name="frequency" required>
			<option value="DAILY">Daily</option>
			<option value="WEEKLY">Weekly</option>
			<option value="CUSTOM">Custom</option>
		</select>

		<fieldset>
			<legend>Days of the week</legend>
			<div class="days">
				{#each weekdays as day}
					<label>
						<input type="checkbox" name="daysOfWeek" value={day.value} />
						{day.label}
					</label>
				{/each}
			</div>
		</fieldset>

		<label for="activity-time">Preferred time</label>
		<input id="activity-time" type="time" name="preferredTime" value="09:00" required />

		<label for="activity-timezone">Timezone</label>
		<input id="activity-timezone" name="timezone" value={data.timezone} maxlength="100" required />

		<button type="submit">Create activity</button>
	</form>
</section>

{#if activeActivities.length > 0}
	<section aria-labelledby="active-heading">
		<h2 id="active-heading">Your activities</h2>
		<div class="activity-grid">
			{#each activeActivities as activity (activity.id)}
				<article class="activity-card">
					<hl-activity-summary
						heading={activity.name}
						done={summaryFor(activity.id).done}
						missed={summaryFor(activity.id).missed}
						completionRate={summaryFor(activity.id).completionRate}
						currentStreak={summaryFor(activity.id).currentStreak}
						longestStreak={summaryFor(activity.id).longestStreak}
						schedule={scheduleFor(activity)}
					></hl-activity-summary>
					{#if activity.description}
						<p>{activity.description}</p>
					{/if}
					<div class="actions">
						<form method="POST" action="?/logDone" use:enhance={enhanceDashboard}>
							<input type="hidden" name="activityId" value={activity.id} />
							<input type="hidden" name="idempotencyKey" value={data.logKeys[activity.id].done} />
							<button type="submit">Log DONE</button>
						</form>
						<form method="POST" action="?/logMissed" use:enhance={enhanceDashboard}>
							<input type="hidden" name="activityId" value={activity.id} />
							<input type="hidden" name="idempotencyKey" value={data.logKeys[activity.id].missed} />
							<button type="submit" class="secondary">Log MISSED</button>
						</form>
						<form method="POST" action="?/complete" use:enhance={enhanceDashboard}>
							<input type="hidden" name="activityId" value={activity.id} />
							<button type="submit" class="secondary">Complete activity</button>
						</form>
						<form method="POST" action="?/delete" use:enhance={enhanceDashboard}>
							<input type="hidden" name="activityId" value={activity.id} />
							<button type="submit" class="danger">Delete activity</button>
						</form>
					</div>
				</article>
			{/each}
		</div>
	</section>
{:else if completedActivities.length === 0}
	<p class="empty-state">No activities yet. Create your first activity to start building a habit.</p>
{/if}

{#if completedActivities.length > 0}
	<section aria-labelledby="completed-heading">
		<h2 id="completed-heading">Completed activities</h2>
		<ul class="completed-list">
			{#each completedActivities as activity (activity.id)}
				<li>
					<hl-activity-summary
						heading={activity.name}
						done={summaryFor(activity.id).done}
						missed={summaryFor(activity.id).missed}
						completionRate={summaryFor(activity.id).completionRate}
						currentStreak={summaryFor(activity.id).currentStreak}
						longestStreak={summaryFor(activity.id).longestStreak}
						schedule={scheduleFor(activity)}
					></hl-activity-summary>
					<form method="POST" action="?/delete" use:enhance={enhanceDashboard}>
						<input type="hidden" name="activityId" value={activity.id} />
						<button type="submit" class="danger">Delete activity</button>
					</form>
				</li>
			{/each}
		</ul>
	</section>
{/if}

<section class="chart-section" aria-label="Activity trends">
	<hl-chart-widget title="DONE activity logs - last 14 days" data={chartData}></hl-chart-widget>
</section>

<style>
	.create-activity,
	.activity-card,
	.completed-list li {
		border: 1px solid #d5deeb;
		border-radius: 0.75rem;
		background: white;
		padding: 1rem;
	}

	.create-activity {
		margin: 1.5rem 0;
	}

	.create-activity form {
		display: grid;
		grid-template-columns: repeat(auto-fit, minmax(12rem, 1fr));
		gap: 0.75rem;
		align-items: center;
	}

	.create-activity fieldset {
		grid-column: 1 / -1;
		border: 1px solid #d5deeb;
		border-radius: 0.4rem;
	}

	.days {
		display: flex;
		flex-wrap: wrap;
		gap: 0.75rem;
	}

	.days label {
		display: flex;
		gap: 0.35rem;
		align-items: center;
	}

	input:not([type='checkbox']),
	select,
	textarea {
		border: 1px solid #aebbd0;
		border-radius: 0.35rem;
		padding: 0.55rem;
		font: inherit;
	}

	textarea {
		min-height: 2.5rem;
	}

	.activity-grid {
		display: grid;
		grid-template-columns: repeat(auto-fit, minmax(18rem, 1fr));
		gap: 1rem;
	}

	.activity-card > p {
		overflow-wrap: anywhere;
	}

	.actions {
		display: flex;
		flex-wrap: wrap;
		gap: 0.5rem;
		margin-top: 0.75rem;
	}

	.actions form,
	.completed-list form {
		display: inline-flex;
	}

	button {
		border: 1px solid #3c72bd;
		border-radius: 0.4rem;
		background: #3c72bd;
		color: white;
		cursor: pointer;
		padding: 0.5rem 0.75rem;
		font: inherit;
	}

	button.secondary {
		background: white;
		color: #203047;
	}

	button.danger {
		border-color: #9c342a;
		background: #9c342a;
	}

	.completed-list {
		display: grid;
		gap: 0.5rem;
		padding: 0;
		list-style: none;
	}

	.completed-list li {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 0.75rem;
	}

	.completed-list hl-activity-summary {
		flex: 1 1 18rem;
	}

	.chart-section {
		margin-top: 1.5rem;
	}

	.empty-state,
	.notice,
	.error {
		border-radius: 0.4rem;
		padding: 0.75rem;
	}

	.empty-state,
	.notice {
		background: #eaf1fb;
	}

	.error {
		background: #fff0ee;
		color: #8c241a;
	}

	.refreshed {
		font-size: 0.875rem;
		color: #5a687c;
	}
</style>
