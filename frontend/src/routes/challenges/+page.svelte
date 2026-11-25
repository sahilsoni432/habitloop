<script lang="ts">
	import { enhance } from '$app/forms';
	import type { SubmitFunction } from '@sveltejs/kit';
	import type { PageProps } from './$types';
	import { dashboardState } from '$lib/state/dashboard.svelte';

	let { data, form }: PageProps = $props();
	let selectedChallengeId = $state('');
	let inviteResult = $state<{ challengeId: string; code: string; expiresAt: string } | null>(null);

	const enhanceChallenges: SubmitFunction = () => async ({ result, update }) => {
		await update();
		if (result.type !== 'success' || !result.data) return;
		if (typeof result.data.message === 'string') dashboardState.flash(result.data.message);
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
	};

	function challengeName(challengeId: string): string {
		return data.challenges.find((challenge) => challenge.id === challengeId)?.name ?? 'Challenge';
	}
</script>

<svelte:head>
	<title>Challenges | HabitLoop</title>
</svelte:head>

<h1>Challenges</h1>
<p>Discover community challenges and build habits together.</p>

{#if dashboardState.flashMessages.length > 0}
	<p class="notice" role="status" aria-live="polite">{dashboardState.flashMessages[0]}</p>
{/if}
{#if form?.error}
	<p class="error" role="alert">{form.error}</p>
{/if}

<section class="panel" aria-labelledby="create-challenge-heading">
	<h2 id="create-challenge-heading">Create a challenge</h2>
	<form method="POST" action="?/create" use:enhance={enhanceChallenges}>
		<label for="challenge-name">Name</label>
		<input id="challenge-name" name="name" maxlength="120" required />

		<label for="challenge-description">Description</label>
		<textarea id="challenge-description" name="description" maxlength="1000"></textarea>

		<label for="challenge-visibility">Visibility</label>
		<select id="challenge-visibility" name="visibility" required>
			<option value="PUBLIC">Public</option>
			<option value="PRIVATE">Private</option>
		</select>

		<label for="challenge-start-date">Start date</label>
		<input id="challenge-start-date" type="date" name="startDate" required />

		<label for="challenge-end-date">End date</label>
		<input id="challenge-end-date" type="date" name="endDate" required />

		<label for="challenge-activity">Activity</label>
		<select id="challenge-activity" name="activityId" required>
			<option value="">Choose an activity</option>
			{#each data.activities as activity (activity.id)}
				<option value={activity.id}>{activity.name}</option>
			{/each}
		</select>
		<button type="submit" disabled={data.activities.length === 0}>Create challenge</button>
	</form>
	{#if data.activities.length === 0}
		<p>Create an active activity before starting a challenge.</p>
	{/if}
</section>

<section class="panel" aria-labelledby="accept-invite-heading">
	<h2 id="accept-invite-heading">Join with an invite</h2>
	<form method="POST" action="?/acceptInvite" use:enhance={enhanceChallenges}>
		<label for="invite-code">Invite code</label>
		<input id="invite-code" name="code" required />
		<label for="invite-activity">Activity</label>
		<select id="invite-activity" name="activityId" required>
			<option value="">Choose an activity</option>
			{#each data.activities as activity (activity.id)}
				<option value={activity.id}>{activity.name}</option>
			{/each}
		</select>
		<button type="submit" disabled={data.activities.length === 0}>Accept invite</button>
	</form>
</section>

{#if inviteResult}
	<p class="notice invite-result" role="status">
		Invite code for {challengeName(inviteResult.challengeId)}: <code>{inviteResult.code}</code>
		Expires {new Date(inviteResult.expiresAt).toLocaleString()}.
	</p>
{/if}

<section aria-labelledby="challenges-heading">
	<h2 id="challenges-heading">Available challenges</h2>
	{#if data.challenges.length === 0}
		<p>No challenges are available yet.</p>
	{:else}
		<div class="challenge-grid">
			{#each data.challenges as challenge (challenge.id)}
				<article class="challenge-item">
					<hl-challenge-card
						challenge-id={challenge.id}
						title={challenge.name}
						description={challenge.description}
						participants={challenge.participants}
						action-label={challenge.isMember ? 'Joined' : 'Join'}
						action-disabled={challenge.isMember}
						onchallenge-join={(event) => (selectedChallengeId = event.detail.challengeId)}
					></hl-challenge-card>
					<p>{challenge.visibility} · {challenge.startDate} – {challenge.endDate}</p>
					{#if challenge.isMember}
						<p>Your group has logged {challenge.doneDays} completion days.</p>
						<div class="actions">
							<form method="POST" action="?/createInvite" use:enhance={enhanceChallenges}>
								<input type="hidden" name="challengeId" value={challenge.id} />
								<button type="submit">Create invite</button>
							</form>
							<form method="POST" action="?/leave" use:enhance={enhanceChallenges}>
								<input type="hidden" name="challengeId" value={challenge.id} />
								<button type="submit" class="secondary">Leave</button>
							</form>
						</div>
					{:else if selectedChallengeId === challenge.id}
						<form method="POST" action="?/join" use:enhance={enhanceChallenges}>
							<input type="hidden" name="challengeId" value={challenge.id} />
							<label for={`join-activity-${challenge.id}`}>Activity to join with</label>
							<select id={`join-activity-${challenge.id}`} name="activityId" required>
								<option value="">Choose an activity</option>
								{#each data.activities as activity (activity.id)}
									<option value={activity.id}>{activity.name}</option>
								{/each}
							</select>
							<button type="submit" disabled={data.activities.length === 0}>Join challenge</button>
						</form>
					{/if}
				</article>
			{/each}
		</div>
	{/if}
</section>

<style>
	.panel,
	.challenge-item {
		border: 1px solid #d5deeb;
		border-radius: 0.75rem;
		background: white;
		padding: 1rem;
		margin: 1rem 0;
	}

	form {
		display: grid;
		grid-template-columns: repeat(auto-fit, minmax(12rem, 1fr));
		gap: 0.65rem;
		align-items: center;
	}

	input,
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

	button {
		border: 1px solid #3c72bd;
		border-radius: 0.4rem;
		background: #3c72bd;
		color: white;
		cursor: pointer;
		padding: 0.5rem 0.75rem;
		font: inherit;
	}

	button:disabled {
		cursor: not-allowed;
		opacity: 0.6;
	}

	button.secondary {
		background: white;
		color: #203047;
	}

	.challenge-grid {
		display: grid;
		grid-template-columns: repeat(auto-fit, minmax(18rem, 1fr));
		gap: 1rem;
	}

	.challenge-item {
		margin: 0;
		overflow-wrap: anywhere;
	}

	.actions {
		display: flex;
		flex-wrap: wrap;
		gap: 0.5rem;
		margin: 0.75rem 0;
	}

	.actions form {
		display: inline-flex;
	}

	.notice,
	.error {
		border-radius: 0.4rem;
		padding: 0.75rem;
	}

	.notice {
		background: #eaf1fb;
	}

	.error {
		background: #fff0ee;
		color: #8c241a;
	}
</style>
