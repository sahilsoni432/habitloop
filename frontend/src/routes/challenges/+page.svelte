<script lang="ts">
	import { tick, untrack } from 'svelte';
	import { enhance } from '$app/forms';
	import type { SubmitFunction } from '@sveltejs/kit';
	import type { PageProps } from './$types';
	import { flashState } from '$lib/state/flash.svelte';
	import { pastelFor } from '$lib/pastel';
	import SegmentedControl from '$lib/components/SegmentedControl.svelte';
	import type { SegmentOption } from '$lib/components/SegmentedControl.svelte';
	import ConfirmButton from '$lib/components/ConfirmButton.svelte';
	import CopyButton from '$lib/components/CopyButton.svelte';
	import Select from '$lib/components/Select.svelte';
	import DatePicker from '$lib/components/DatePicker.svelte';
	import { challengeStatus, pluralizeCount } from '$lib/community';
	import { popover } from '$lib/popover';
	import { markSubmitPending } from '$lib/form-pending';

	let { data }: PageProps = $props();
	let selectedChallengeId = $state('');
	let inviteResult = $state<{ challengeId: string; code: string; expiresAt: string } | null>(null);
	let visibility = $state('PUBLIC');
	let createOpen = $state(untrack(() => data.challenges.length === 0));
	let visibilityControlVersion = $state(0);
	let startDate = $state('');
	let endDate = $state('');
	let inlineErrors = $state<Record<string, string>>({});
	const activityOptions = $derived(data.activities.map((activity) => ({ value: activity.id, label: activity.name })));
	const visibilityOptions: readonly SegmentOption[] = [
		{ value: 'PUBLIC', label: 'Public' },
		{ value: 'PRIVATE', label: 'Private' }
	];

	const enhanceChallenges: SubmitFunction = ({ formElement, submitter }) => {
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
					return;
				}
				if (result.type !== 'success' || !result.data) return;
				delete inlineErrors[formId];
				if (typeof result.data.message === 'string') flashState.show(result.data.message, 'success');
				if (formElement.getAttribute('action')?.endsWith('?/create')) {
					createOpen = false;
					visibility = 'PUBLIC';
					visibilityControlVersion += 1;
				}
				if (
					typeof result.data.challengeId === 'string' &&
					typeof result.data.inviteCode === 'string' &&
					typeof result.data.expiresAt === 'string'
				) {
					inviteResult = {
						challengeId: result.data.challengeId,
						code: result.data.inviteCode,
						expiresAt: result.data.expiresAt
					};
				}
			} finally {
				restorePending();
			}
		};
	};

	function formatDate(date: string): string {
		const parsed = new Date(`${date}T00:00:00Z`);
		if (Number.isNaN(parsed.valueOf())) return date;
		return new Intl.DateTimeFormat('en-GB', { day: '2-digit', month: 'short', timeZone: 'UTC' }).format(parsed);
	}

	function closeActionMenu(event: SubmitEvent) {
		const menu = (event.currentTarget as HTMLFormElement).closest('details');
		if (menu) menu.open = false;
	}

	async function toggleCreate() {
		createOpen = !createOpen;
		if (createOpen) {
			await tick();
			document.getElementById('create-challenge')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
		}
	}
</script>

<svelte:head>
	<title>Challenges | HabitLoop</title>
</svelte:head>

<div class="page-header">
	<div>
		<h1><span class="gradient-word">Challenges</span> together</h1>
		<p>Small steps feel lighter when you take them as a team.</p>
	</div>
	<button class="btn btn-primary" type="button" onclick={toggleCreate}>＋ New challenge</button>
</div>

<details id="create-challenge" class="card pastel-peach panel" bind:open={createOpen}>
	<summary>Create a challenge <span aria-hidden="true">✨</span></summary>
	<form class="form-grid challenge-create-form" method="POST" action="?/create" data-form-id="create" use:enhance={enhanceChallenges}>
		<div class="field full-row">
			<label for="challenge-name">Name</label>
			<input id="challenge-name" name="name" maxlength="120" placeholder="e.g. 10 mindful mornings" required />
		</div>
		<div class="field full-row">
			<label for="challenge-description">Description</label>
			<textarea id="challenge-description" name="description" placeholder="What will your group work toward?" maxlength="1000"></textarea>
		</div>
		<div class="full-row">
			{#key visibilityControlVersion}
				<SegmentedControl name="visibility" label="Visibility" options={visibilityOptions} bind:value={visibility} />
			{/key}
		</div>
		<div class="date-activity-row">
			<div class="field">
				<label for="challenge-start-date">Start date</label>
				<DatePicker id="challenge-start-date" name="startDate" label="Start date" bind:value={startDate} />
			</div>
			<div class="field">
				<label for="challenge-end-date">End date</label>
				<DatePicker id="challenge-end-date" name="endDate" label="End date" bind:value={endDate} min={startDate} />
			</div>
			<div class="field">
				<label for="challenge-activity">Activity</label>
				<Select id="challenge-activity" name="activityId" label="Activity" options={activityOptions} required />
			</div>
		</div>
		<button class="btn btn-primary full-row" type="submit" disabled={data.activities.length === 0}>Create challenge</button>
		{#if inlineErrors.create}<p class="field-error full-row" role="alert">{inlineErrors.create}</p>{/if}
	</form>
	{#if data.activities.length === 0}<p class="hint">Create an active habit before starting a challenge.</p>{/if}
</details>

<section class="invite-strip card pastel-mint" aria-labelledby="accept-invite-heading">
	<div>
		<h2 id="accept-invite-heading">Have an invite? <span aria-hidden="true">🎟️</span></h2>
		<p>Join a private challenge with a friend’s code.</p>
	</div>
	<form class="invite-form" method="POST" action="?/acceptInvite" data-form-id="accept-invite" use:enhance={enhanceChallenges}>
		<div class="field">
			<label for="invite-code">Invite code</label>
			<input id="invite-code" name="code" placeholder="Paste code" required />
		</div>
		<div class="field"><label for="invite-activity">Activity</label><Select id="invite-activity" name="activityId" label="Activity" options={activityOptions} required /></div>
		<button class="btn btn-primary" type="submit" disabled={data.activities.length === 0}>Join</button>
		{#if inlineErrors['accept-invite']}<p class="field-error full-row" role="alert">{inlineErrors['accept-invite']}</p>{/if}
	</form>
</section>

<section aria-labelledby="challenges-heading">
	<div class="section-heading">
		<div><h2 id="challenges-heading">Your community</h2><p>Find a rhythm with people cheering you on.</p></div>
		<span class="badge badge-muted">{pluralizeCount(data.challenges.length, 'challenge')}</span>
	</div>
	{#if data.challenges.length === 0}
		<div class="empty">
			<span class="empty-blob" aria-hidden="true">✦</span>
			<h3>No challenges yet</h3>
			<p>Create one or join with a friend’s invite to get started.</p>
			<button class="btn btn-primary" type="button" onclick={toggleCreate}>＋ Start a challenge</button>
		</div>
	{:else}
		<div class="challenge-grid">
			{#each data.challenges as challenge (challenge.id)}
				{@const status = challengeStatus(challenge.startDate, challenge.endDate, data.today)}
				{@const completion = Math.min(100, Math.round((challenge.myDoneDays / status.totalDays) * 100))}
				<article class={`card pastel-${pastelFor(challenge.id)} card-accent challenge-item`} style={`--hl-item-accent: var(--hl-${pastelFor(challenge.id)}-strong)`}>
					<div class="challenge-topline">
						<span class={`badge ${challenge.visibility === 'PUBLIC' ? 'badge-success' : 'badge-warning'}`}>{challenge.visibility === 'PUBLIC' ? 'Public' : 'Private'}</span>
						<span class="date-chip">{formatDate(challenge.startDate)} → {formatDate(challenge.endDate)}</span>
						{#if challenge.isOwner}
							<details class="action-menu challenge-menu" use:popover>
								<summary aria-label={`More actions for ${challenge.name}`}>⋯</summary>
								<div class="menu-items">
									<form method="POST" action="?/deleteChallenge" data-form-id={`delete-challenge-${challenge.id}`} onsubmit={closeActionMenu} use:enhance={enhanceChallenges}>
										<input type="hidden" name="challengeId" value={challenge.id} />
										<ConfirmButton label="Delete challenge" />
										{#if inlineErrors[`delete-challenge-${challenge.id}`]}<p class="field-error" role="alert">{inlineErrors[`delete-challenge-${challenge.id}`]}</p>{/if}
									</form>
								</div>
							</details>
						{/if}
					</div>
					<div class="challenge-status" role="status">
						{#if status.status === 'UPCOMING'}
							<span class="badge badge-warning">Upcoming · starts in {status.daysUntilStart} days</span>
						{:else if status.status === 'ACTIVE'}
							<span class="badge badge-success">Active · {status.daysLeft} days left</span>
						{:else}
							<span class="badge badge-muted">Finished 🏁</span>
						{/if}
					</div>
					<div class="challenge-content">
						<hl-challenge-card
							challenge-id={challenge.id}
							title={challenge.name}
							description={challenge.description}
							participants={challenge.participants}
							action-label={challenge.isMember ? 'Joined ✓' : 'Join challenge'}
							action-disabled={challenge.isMember || undefined}
							onchallenge-join={(event) => (selectedChallengeId = event.detail.challengeId)}
						></hl-challenge-card>
						<div class="challenge-facts">
								{#if challenge.participants > 0}
									<span class="participant-stack" aria-label={pluralizeCount(challenge.participants, 'participant')}>
										{#each Array.from({ length: Math.min(challenge.participants, 5) }, (_, index) => index) as dot (dot)}
											<span class="avatar-dot" aria-hidden="true" style={`--dot-index:${dot}`}></span>
										{/each}
										<strong>{challenge.participants}</strong>
									</span>
								{/if}
							<span class="completion-chip"><span aria-hidden="true">🔥</span> {challenge.doneDays} completion days</span>
						</div>
							{#if challenge.isMember && challenge.memberActivityId && !challenge.memberActivityMissing}
								<div class="member-progress">
									<strong>Counts: {challenge.memberActivityName ?? 'your habit'}</strong>
									<span>{challenge.myDoneDays} / {status.totalDays} days done</span>
									<div class="progress-track" role="progressbar" aria-label={`${challenge.myDoneDays} of ${status.totalDays} days done`} aria-valuemin="0" aria-valuemax={status.totalDays} aria-valuenow={Math.min(challenge.myDoneDays, status.totalDays)}>
										<span style={`--progress:${completion}%`}></span>
									</div>
									<p>Progress fills automatically each day you complete {challenge.memberActivityName ?? 'your habit'} — no extra step needed.</p>
								</div>
							{/if}
					</div>
					{#if challenge.isMember}
							{#if challenge.memberActivityMissing}
								<p class="field-error linked-habit-missing" role="status">Your linked habit was deleted — leave and rejoin with another habit.</p>
							{:else if challenge.memberActivityId}
								<form class="log-challenge-form" method="POST" action="?/logToday" data-form-id={`log-today-${challenge.id}`} use:enhance={enhanceChallenges}>
									<input type="hidden" name="challengeId" value={challenge.id} />
									<input type="hidden" name="activityId" value={challenge.memberActivityId} />
									<input type="hidden" name="idempotencyKey" value={data.logKeys[challenge.id]} />
									<button class="btn btn-primary" type="submit" disabled={challenge.doneToday}>✓ Log today</button>
									{#if challenge.doneToday}<span class="today-chip done-today" role="status">✓ Done today</span>{/if}
									{#if inlineErrors[`log-today-${challenge.id}`]}<p class="field-error" role="alert">{inlineErrors[`log-today-${challenge.id}`]}</p>{/if}
								</form>
							{/if}
						{#if inviteResult?.challengeId === challenge.id}
							<div class="invite-ticket">
								<div><span class="ticket-label">Your invite code</span><code>{inviteResult.code}</code></div>
								<CopyButton text={inviteResult.code} label="Copy invite" />
								<small>Expires {new Date(inviteResult.expiresAt).toLocaleString()}.</small>
							</div>
						{/if}
						<div class="challenge-actions">
							<form method="POST" action="?/createInvite" data-form-id={`invite-${challenge.id}`} use:enhance={enhanceChallenges}>
								<input type="hidden" name="challengeId" value={challenge.id} />
								<button class="btn btn-secondary btn-sm" type="submit">Invite friends</button>
								{#if inlineErrors[`invite-${challenge.id}`]}<p class="field-error" role="alert">{inlineErrors[`invite-${challenge.id}`]}</p>{/if}
							</form>
							<form method="POST" action="?/leave" data-form-id={`leave-${challenge.id}`} use:enhance={enhanceChallenges}>
								<input type="hidden" name="challengeId" value={challenge.id} />
								<ConfirmButton label="Leave" variant="secondary" />
								{#if inlineErrors[`leave-${challenge.id}`]}<p class="field-error" role="alert">{inlineErrors[`leave-${challenge.id}`]}</p>{/if}
							</form>
						</div>
					{:else if selectedChallengeId === challenge.id}
						<form class="join-form" method="POST" action="?/join" data-form-id={`join-${challenge.id}`} use:enhance={enhanceChallenges}>
							<input type="hidden" name="challengeId" value={challenge.id} />
							<div class="field">
								<label for={`join-activity-${challenge.id}`}>Activity to join with</label>
								<Select id={`join-activity-${challenge.id}`} name="activityId" label="Activity to join with" options={activityOptions} required />
							</div>
							<button class="btn btn-primary" type="submit" disabled={data.activities.length === 0}>Join challenge</button>
							{#if inlineErrors[`join-${challenge.id}`]}<p class="field-error" role="alert">{inlineErrors[`join-${challenge.id}`]}</p>{/if}
						</form>
					{/if}
				</article>
			{/each}
		</div>
	{/if}
</section>

<style>
	.page-header { align-items: center; }
	.page-header h1 { margin-bottom: 0.4rem; }
	.panel { margin: 0 0 1.25rem; scroll-margin-top: 90px; }
	.panel summary { cursor: pointer; font-family: 'Bricolage Grotesque Variable', sans-serif; font-size: 1.25rem; font-weight: 700; }
	.challenge-create-form { padding-top: 1rem; }
	.full-row { grid-column: 1 / -1; }
	.date-activity-row { display: grid; grid-column: 1 / -1; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: var(--hl-space-3); }
	.invite-strip { display: grid; grid-template-columns: minmax(12rem, 0.75fr) 1.5fr; align-items: center; gap: 1rem; margin-bottom: 1.5rem; }
	.invite-strip h2, .invite-strip p { margin: 0; }
	.invite-strip p, .section-heading p { color: var(--hl-muted); font-size: 0.88rem; }
	.invite-form { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) auto; align-items: end; gap: 0.6rem; }
	.section-heading { display: flex; align-items: center; justify-content: space-between; gap: 1rem; margin-bottom: 0.8rem; }
	.section-heading h2, .section-heading p { margin: 0; }
	.challenge-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 18rem), 1fr)); gap: 1rem; }
	.challenge-item { position: relative; min-width: 0; overflow-wrap: anywhere; }
	.challenge-topline { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 0.5rem; }
	.date-chip, .days-left, .completion-chip { border-radius: 999px; padding: 0.25rem 0.65rem; background: rgb(255 255 255 / 35%); color: var(--hl-muted); font-size: 0.77rem; font-weight: 650; }
	.challenge-status { margin-top: 0.55rem; }
	.challenge-content { padding: 0.7rem 0; }
	.challenge-content :global(h2) { font-size: 1.3rem; }
	.challenge-content :global(button) { margin-top: 0.5rem; }
	.linked-habit-missing { margin: 0.25rem 0 0.75rem; }
	.challenge-facts { display: flex; flex-wrap: wrap; align-items: center; gap: 0.5rem; margin-top: 0.75rem; }
	.days-left { background: var(--hl-lemon); color: var(--hl-lemon-strong); }
	.participant-stack { display: inline-flex; align-items: center; padding-left: 0.2rem; }
	.avatar-dot { width: 1.3rem; height: 1.3rem; margin-left: -0.2rem; border: 2px solid var(--hl-peach-soft); border-radius: 50%; background: var(--hl-primary-gradient); }
	.avatar-dot:nth-child(even) { background: var(--hl-mint-mid); }
	.participant-stack strong { margin-left: 0.25rem; color: var(--hl-muted); font-size: 0.76rem; }
	.completion-chip { background: var(--hl-lemon); color: var(--hl-lemon-strong); }
	.invite-ticket { display: grid; grid-template-columns: 1fr auto; gap: 0.2rem 0.5rem; align-items: center; margin: 0.4rem 0 0.8rem; padding: 0.8rem; border: 1px dashed var(--hl-peach-strong); border-radius: 16px; background: var(--hl-peach-soft); }
	.invite-ticket > div { display: grid; }
	.ticket-label { color: var(--hl-muted); font-size: 0.75rem; }
	.invite-ticket code { color: var(--hl-primary-strong); font-size: 1.2rem; font-weight: 800; letter-spacing: 0.12em; overflow-wrap: anywhere; }
	.invite-ticket small { grid-column: 1 / -1; color: var(--hl-muted); }
	.challenge-actions { display: flex; flex-wrap: wrap; gap: 0.5rem; }
	.challenge-actions form { display: inline-flex; }
	.challenge-actions .confirm-control { display: inline-flex; }
	.join-form { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: end; gap: 0.65rem; }
	.member-progress { display: grid; gap: 0.3rem; margin-top: 0.8rem; }
	.member-progress strong { font-size: 0.88rem; }
	.member-progress > span { color: var(--hl-muted); font-size: 0.8rem; }
	.member-progress p { margin: 0.1rem 0 0; color: var(--hl-muted); font-size: 0.78rem; }
	.progress-track { height: 0.6rem; overflow: hidden; border-radius: 999px; background: rgb(255 122 89 / 18%); }
	.progress-track span { display: block; width: var(--progress); height: 100%; border-radius: inherit; background: var(--hl-primary-gradient); }
	.log-challenge-form { display: grid; justify-items: start; gap: 0.35rem; margin: 0.4rem 0 0.8rem; }
	.challenge-menu .menu-items { bottom: auto; top: calc(100% + 0.4rem); }
	.empty { justify-items: center; margin-bottom: 1.5rem; text-align: center; }
	@media (max-width: 768px) { .invite-strip { grid-template-columns: 1fr; } }
	@media (max-width: 640px) {
		.page-header { align-items: flex-start; }
		.page-header .btn { flex: 0 0 auto; min-height: 42px; padding-inline: 0.7rem; }
		.invite-form, .join-form { grid-template-columns: minmax(0, 1fr); }
		.date-activity-row { grid-template-columns: minmax(0, 1fr); }
	}
</style>
