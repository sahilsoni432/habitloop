<script lang="ts">
	import { invalidateAll } from '$app/navigation';
	import { enhance } from '$app/forms';
	import { tick, untrack } from 'svelte';
	import type { SubmitFunction } from '@sveltejs/kit';
	import type { PageProps } from './$types';
	import { dashboardKpis, toChartData } from '$lib/dashboard';
	import { formatTime } from '$lib/community';
	import { pastelFor } from '$lib/pastel';
	import TimezoneField from '$lib/components/TimezoneField.svelte';
	import DayPicker from '$lib/components/DayPicker.svelte';
	import SegmentedControl from '$lib/components/SegmentedControl.svelte';
	import type { SegmentOption } from '$lib/components/SegmentedControl.svelte';
	import ConfirmButton from '$lib/components/ConfirmButton.svelte';
	import TimePicker from '$lib/components/TimePicker.svelte';
	import { popover } from '$lib/popover';
	import { markSubmitPending } from '$lib/form-pending';
	import { confettiBurst } from '$lib/confetti';
	import { dashboardState } from '$lib/state/dashboard.svelte';
	import { flashState } from '$lib/state/flash.svelte';
	import type { ChartDatum } from '$lib/wc/hl-chart-widget';

	let { data }: PageProps = $props();
	const chartData: ChartDatum[] = $derived(toChartData(data.trends));
	const activeActivities = $derived(data.activities.filter((activity) => activity.status === 'ACTIVE'));
	const completedActivities = $derived(data.activities.filter((activity) => activity.status === 'COMPLETED'));
	const firstName = $derived((data.profile?.displayName ?? 'friend').trim().split(/\s+/)[0] || 'friend');
	const kpis = $derived(
		dashboardKpis(data.activities, data.summaries, data.trends, data.todayStates)
	);
	const frequencyOptions: readonly SegmentOption[] = [
		{ value: 'DAILY', label: 'Every day' },
		{ value: 'CUSTOM', label: 'Specific days' }
	];
	let frequency = $state('DAILY');
	let selectedDays = $state<number[]>([]);
	let composerOpen = $state(untrack(() => data.activities.length === 0));
	let frequencyControlVersion = $state(0);
	let inlineErrors = $state<Record<string, string>>({});
	let analyticsToastShown = $state(false);

	const enhanceDashboard: SubmitFunction = ({ formElement, submitter }) => {
		const restorePending = markSubmitPending(formElement, submitter);
		return async ({ result, update }) => {
			try {
				restorePending();
				await update();
				formElement.dispatchEvent(new Event('habitloop:action-complete'));
				const formId = formElement.dataset.formId ?? '';
				if (result.type === 'failure' && typeof result.data?.error === 'string') {
					inlineErrors[formId] = result.data.error;
					flashState.show(result.data.error, 'error');
				} else if (result.type === 'success' && result.data) {
					delete inlineErrors[formId];
					const doneAction = formElement.getAttribute('action')?.endsWith('?/logDone');
					if (doneAction) {
						confettiBurst();
						flashState.show('Logged! Nice work 🎉', 'success');
					} else if (typeof result.data.message === 'string') {
						flashState.show(result.data.message, 'success');
					}
					if (formElement.getAttribute('action')?.endsWith('?/createActivity')) {
						composerOpen = false;
						frequency = 'DAILY';
						frequencyControlVersion += 1;
					}
				}
			} finally {
				restorePending();
			}
	};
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
		const frequency = activity.frequency === 'DAILY' ? 'Every day' : 'Specific days';
		return `${frequency} · ${formatTime(activity.preferredTime)}`;
	}

	async function toggleComposer() {
		composerOpen = !composerOpen;
		if (composerOpen) {
			await tick();
			document.getElementById('habit-composer')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
		}
	}

	function closeActionMenu(event: SubmitEvent) {
		const menu = (event.currentTarget as HTMLFormElement).closest('details');
		if (menu) menu.open = false;
	}

	$effect(() => {
		data.activities;
		dashboardState.markRefreshed();
		const interval = setInterval(() => {
			if (!document.hidden) void invalidateAll();
		}, 10_000);
		return () => clearInterval(interval);
	});

	$effect(() => {
		if (data.analyticsFailed && !analyticsToastShown) {
			flashState.show('Analytics are temporarily unavailable. Activity actions are still available.', 'error');
			analyticsToastShown = true;
		} else if (!data.analyticsFailed) {
			analyticsToastShown = false;
		}
	});
</script>

<svelte:head>
	<title>Dashboard | HabitLoop</title>
</svelte:head>

<div class="page-header">
	<div>
		<h1>Hey <span class="gradient-word">{firstName}</span> <span aria-hidden="true">👋</span></h1>
		<p>Let’s keep the streak alive.</p>
	</div>
	<button class="btn btn-primary" type="button" onclick={toggleComposer}>＋ New habit</button>
</div>

{#if dashboardState.lastRefreshedAt}
	<p class="refreshed">Last refreshed · {formatTime(dashboardState.lastRefreshedAt)}</p>
{/if}

<section class="kpi-grid" aria-label="Habit overview">
	<div class="stat pastel-peach">
		<span class="kpi-icon" aria-hidden="true">✦</span>
		<strong>{kpis.activeHabits}</strong>
		<span>Active habits</span>
	</div>
	<div class="stat pastel-mint">
		<span class="kpi-icon" aria-hidden="true">✓</span>
		<strong>{kpis.doneToday}/{kpis.doneTarget}</strong>
		<span>Done today</span>
	</div>
	<div class="stat pastel-lemon">
		<span class="kpi-icon" aria-hidden="true">🔥</span>
		<strong>{kpis.bestCurrentStreak}</strong>
		<span>Best current streak</span>
	</div>
	<div class="stat pastel-pink">
		<span class="kpi-icon" aria-hidden="true">◌</span>
		<span class="mini-ring" style={`--ring-progress: ${kpis.fourteenDayCompletionPercent * 3.6}deg`}>
			<strong>{kpis.fourteenDayCompletionPercent}%</strong>
		</span>
		<span>14-day completion</span>
	</div>
</section>

<details id="habit-composer" class="card pastel-peach create-activity" bind:open={composerOpen}>
	<summary>Start a new habit <span aria-hidden="true">✨</span></summary>
	<form class="habit-form" method="POST" action="?/createActivity" data-form-id="create-activity" use:enhance={enhanceDashboard}>
		<div class="field full-row">
			<label for="activity-name">Name</label>
			<input id="activity-name" name="name" placeholder="e.g. Morning run" maxlength="120" required />
		</div>
		<div class="field full-row">
			<label for="activity-description">Description</label>
			<textarea id="activity-description" name="description" placeholder="A little thing you’d like to do regularly..." maxlength="1000"></textarea>
		</div>
		<div class="full-row">
			{#key frequencyControlVersion}
				<SegmentedControl name="frequency" label="Frequency" options={frequencyOptions} bind:value={frequency} />
			{/key}
		</div>
		{#if frequency === 'CUSTOM'}
			<div class="full-row"><DayPicker bind:value={selectedDays} /></div>
		{/if}
		<div class="field">
			<label for="activity-time">Preferred time</label>
			<TimePicker id="activity-time" name="preferredTime" label="Preferred time" value="09:00" />
		</div>
		<div class="field">
			<span class="field-label">Timezone</span>
			<TimezoneField name="timezone" value={data.timezone} />
		</div>
		<button class="btn btn-primary full-row" type="submit">Add habit</button>
		{#if inlineErrors['create-activity']}<p class="field-error full-row" role="alert">{inlineErrors['create-activity']}</p>{/if}
	</form>
</details>

{#if activeActivities.length > 0}
	<section aria-labelledby="active-heading">
		<h2 id="active-heading">Your habits</h2>
		<div class="activity-grid">
			{#each activeActivities as activity (activity.id)}
				{@const summary = summaryFor(activity.id)}
				<article class={`card pastel-${pastelFor(activity.id)} card-accent activity-card`} style={`--hl-item-accent: var(--hl-${pastelFor(activity.id)}-strong)`}>
					<header class="habit-heading">
						<span class="habit-initial" aria-hidden="true">{activity.name.slice(0, 1).toLocaleUpperCase()}</span>
						<div class="habit-title">
							<h3>{activity.name}</h3>
							<span class="schedule-chip">{scheduleFor(activity)}</span>
						</div>
					</header>
					{#if activity.description}<p class="description">{activity.description}</p>{/if}
					<div class="habit-stats">
						<span class="progress-ring" style={`--ring-progress: ${Math.max(0, Math.min(100, Math.round(summary.completionRate * 100))) * 3.6}deg`}>
							<strong>{Math.round(summary.completionRate * 100)}%</strong>
						</span>
						<span class="streak-chip"><span aria-hidden="true">🔥</span> {summary.currentStreak}-day streak · best {summary.longestStreak}</span>
						<span class="count-chip">{summary.done} done · {summary.missed} missed</span>
					</div>
					<div class="habit-actions">
						{#if data.todayStates[activity.id] === 'DONE'}
							<span class="today-chip done-today" role="status">✓ Done today</span>
						{:else if data.todayStates[activity.id] === 'MISSED'}
							<span class="today-chip missed-today" role="status">Missed today</span>
							<form method="POST" action="?/logDone" data-form-id={`log-done-${activity.id}`} use:enhance={enhanceDashboard}>
								<input type="hidden" name="activityId" value={activity.id} />
								<input type="hidden" name="idempotencyKey" value={data.logKeys[activity.id].done} />
								<button class="btn btn-primary done-button" type="submit">Actually did it ✓</button>
								{#if inlineErrors[`log-done-${activity.id}`]}<p class="field-error" role="alert">{inlineErrors[`log-done-${activity.id}`]}</p>{/if}
							</form>
						{:else}
							<form method="POST" action="?/logDone" data-form-id={`log-done-${activity.id}`} use:enhance={enhanceDashboard}>
								<input type="hidden" name="activityId" value={activity.id} />
								<input type="hidden" name="idempotencyKey" value={data.logKeys[activity.id].done} />
								<button class="btn btn-primary done-button" type="submit">✓ Done</button>
								{#if inlineErrors[`log-done-${activity.id}`]}<p class="field-error" role="alert">{inlineErrors[`log-done-${activity.id}`]}</p>{/if}
							</form>
							<form method="POST" action="?/logMissed" data-form-id={`log-missed-${activity.id}`} use:enhance={enhanceDashboard}>
								<input type="hidden" name="activityId" value={activity.id} />
								<input type="hidden" name="idempotencyKey" value={data.logKeys[activity.id].missed} />
								<button class="btn btn-secondary" type="submit">Missed</button>
								{#if inlineErrors[`log-missed-${activity.id}`]}<p class="field-error" role="alert">{inlineErrors[`log-missed-${activity.id}`]}</p>{/if}
							</form>
						{/if}
						<details class="action-menu" use:popover>
							<summary aria-label={`More actions for ${activity.name}`}>⋯</summary>
							<div class="menu-items">
								<form method="POST" action="?/complete" data-form-id={`complete-${activity.id}`} onsubmit={closeActionMenu} use:enhance={enhanceDashboard}>
									<input type="hidden" name="activityId" value={activity.id} />
									<button class="btn btn-ghost btn-sm menu-item" type="submit">Mark complete</button>
									{#if inlineErrors[`complete-${activity.id}`]}<p class="field-error" role="alert">{inlineErrors[`complete-${activity.id}`]}</p>{/if}
								</form>
								<form method="POST" action="?/delete" data-form-id={`delete-${activity.id}`} onsubmit={closeActionMenu} use:enhance={enhanceDashboard}>
									<input type="hidden" name="activityId" value={activity.id} />
									<ConfirmButton label="Delete" />
									{#if inlineErrors[`delete-${activity.id}`]}<p class="field-error" role="alert">{inlineErrors[`delete-${activity.id}`]}</p>{/if}
								</form>
							</div>
						</details>
					</div>
				</article>
			{/each}
		</div>
	</section>
{:else if completedActivities.length === 0}
	<div class="empty habit-empty">
		<span class="empty-blob" aria-hidden="true">✦</span>
		<h2>Your first habit starts small</h2>
		<p>Add something you’d like to do regularly and we’ll help you keep it going.</p>
		<button class="btn btn-primary" type="button" onclick={toggleComposer}>＋ Create your first habit</button>
	</div>
{/if}

{#if completedActivities.length > 0}
	<section aria-labelledby="completed-heading">
		<h2 id="completed-heading">Completed habits</h2>
		<ul class="completed-list">
			{#each completedActivities as activity (activity.id)}
				<li class={`card pastel-${pastelFor(activity.id)} card-accent`} style={`--hl-item-accent: var(--hl-${pastelFor(activity.id)}-strong)`}>
					<span class="completed-mark" aria-hidden="true">✓</span>
					<div><strong>{activity.name}</strong><span>{summaryFor(activity.id).done} done · {summaryFor(activity.id).missed} missed</span></div>
					<span class="badge badge-success">Completed ✓</span>
					<form method="POST" action="?/delete" data-form-id={`delete-${activity.id}`} use:enhance={enhanceDashboard}>
						<input type="hidden" name="activityId" value={activity.id} />
						<ConfirmButton label="Delete" />
						{#if inlineErrors[`delete-${activity.id}`]}<p class="field-error" role="alert">{inlineErrors[`delete-${activity.id}`]}</p>{/if}
					</form>
				</li>
			{/each}
		</ul>
	</section>
{/if}

<section class="chart-section card pastel-sky" aria-label="Activity trends">
	{#if data.analyticsFailed}<p class="chart-error field-error" role="alert">Analytics are temporarily unavailable. Activity actions are still available.</p>{/if}
	<hl-chart-widget title="Your momentum · last 14 days" data={chartData}></hl-chart-widget>
</section>

<style>
	.page-header { align-items: center; }
	.page-header h1 { margin-bottom: 0.4rem; }
	.refreshed { display: inline-flex; margin: -0.75rem 0 1rem; padding: 0.25rem 0.7rem; border-radius: 999px; background: var(--hl-peach); color: var(--hl-muted); font-size: 0.78rem; }
	.kpi-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 0.8rem; margin-bottom: 1.5rem; }
	.stat { min-height: 132px; position: relative; }
	.stat.pastel-peach { background: var(--hl-peach); border-color: var(--hl-peach-border); }
	.stat.pastel-mint { background: var(--hl-mint); border-color: var(--hl-mint-border); }
	.stat.pastel-lemon { background: var(--hl-lemon); border-color: var(--hl-lemon-border); }
	.stat.pastel-pink { background: var(--hl-pink); border-color: var(--hl-pink-border); }
	.kpi-icon { position: absolute; top: 0.65rem; right: 0.8rem; font-size: 1.25rem !important; color: var(--hl-primary-strong) !important; }
	.mini-ring, .progress-ring { display: grid; flex: 0 0 auto; place-items: center; border-radius: 50%; background: conic-gradient(var(--hl-primary) var(--ring-progress), rgb(255 122 89 / 18%) 0); }
	.mini-ring { width: 52px; height: 52px; }
	.mini-ring strong { display: grid; width: 42px; height: 42px; place-items: center; border-radius: 50%; background: var(--hl-pink); font-size: 0.8rem; }
	.create-activity { margin: 0 0 1.5rem; scroll-margin-top: 90px; }
	.create-activity summary { cursor: pointer; font-family: 'Bricolage Grotesque Variable', sans-serif; font-size: 1.25rem; font-weight: 700; }
	.habit-form { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--hl-space-4); align-items: end; padding-top: 1rem; }
	.full-row { grid-column: 1 / -1; }
	.activity-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 18rem), 1fr)); gap: 1rem; }
	.activity-card { min-width: 0; }
	.habit-heading { display: flex; align-items: center; gap: 0.75rem; }
	.habit-initial { display: grid; width: 2.65rem; height: 2.65rem; flex: 0 0 auto; place-items: center; border: 2px solid rgb(255 255 255 / 54%); border-radius: 50%; background: var(--hl-primary-gradient); color: var(--hl-text); font-weight: 800; }
	.habit-title { min-width: 0; }
	.habit-title h3 { margin: 0 0 0.2rem; overflow-wrap: anywhere; }
	.schedule-chip, .streak-chip, .count-chip { display: inline-flex; align-items: center; border-radius: 999px; padding: 0.2rem 0.6rem; background: rgb(255 255 255 / 32%); color: var(--hl-muted); font-size: 0.75rem; }
	.description { color: var(--hl-muted); overflow-wrap: anywhere; }
	.habit-stats { display: flex; flex-wrap: wrap; align-items: center; gap: 0.55rem; margin: 1rem 0; }
	.progress-ring { width: 58px; height: 58px; background: conic-gradient(var(--hl-primary) var(--ring-progress), rgb(255 122 89 / 18%) 0); }
	.progress-ring strong { display: grid; width: 47px; height: 47px; place-items: center; border-radius: 50%; background: var(--hl-card-tint); font-size: 0.8rem; }
	.streak-chip { background: var(--hl-lemon); color: var(--hl-lemon-strong); font-weight: 700; }
	.habit-actions { display: flex; align-items: center; flex-wrap: wrap; gap: 0.5rem; }
	.habit-actions form { display: inline-flex; }
	.today-chip { display: inline-flex; min-height: 36px; align-items: center; padding: 0.35rem 0.7rem; border-radius: 999px; font-size: 0.82rem; font-weight: 750; }
	.done-today { background: var(--hl-mint); color: var(--hl-mint-strong); }
	.missed-today { background: var(--hl-lemon); color: var(--hl-lemon-strong); }
	.habit-actions .field-error { flex-basis: 100%; }
	.done-button { min-width: 7rem; }
	.completed-list { display: grid; gap: 0.6rem; padding: 0; list-style: none; }
	.completed-list li.card { display: flex; align-items: center; gap: 0.8rem; padding: 0.6rem 0.75rem; border-color: var(--hl-peach-border); background: var(--hl-peach-soft); box-shadow: none; color: var(--hl-muted); }
	.completed-list li > div { display: grid; flex: 1; }
	.completed-list li > div span { color: var(--hl-muted); font-size: 0.8rem; }
	.completed-mark { display: grid; width: 2rem; height: 2rem; place-items: center; border-radius: 50%; background: var(--hl-mint); color: var(--hl-mint-strong); font-weight: 800; }
	.chart-section { margin-top: 1.5rem; }
	.chart-error { margin: 0 0 0.75rem; }
	.habit-empty { justify-items: center; text-align: center; }
	.empty-blob { display: grid; width: 4.5rem; height: 4.5rem; place-items: center; border-radius: 42% 58% 63% 37% / 47% 42% 58% 53%; background: var(--hl-primary-gradient); color: var(--hl-text); font-size: 2rem; }
	@media (max-width: 768px) { .kpi-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
	@media (max-width: 640px) {
		.page-header { align-items: flex-start; }
		.page-header .btn { flex: 0 0 auto; min-height: 42px; padding-inline: 0.75rem; }
		.habit-form { grid-template-columns: minmax(0, 1fr); }
		.full-row { grid-column: 1; }
		.completed-list li { align-items: flex-start; flex-wrap: wrap; }
	}
</style>
