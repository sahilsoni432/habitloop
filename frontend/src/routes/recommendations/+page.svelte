<script lang="ts">
	import { enhance } from '$app/forms';
	import type { SubmitFunction } from '@sveltejs/kit';
	import type { PageProps } from './$types';
	import { confidencePercent, formatSchedule, groupRecommendations } from '$lib/community';
	import { flashState } from '$lib/state/flash.svelte';
	import { pastelFor } from '$lib/pastel';
	import { markSubmitPending } from '$lib/form-pending';

	let { data }: PageProps = $props();
	let inlineErrors = $state<Record<string, string>>({});
	const groups = $derived(groupRecommendations(data.recommendations));

	const enhanceRecommendations: SubmitFunction = ({ formElement, submitter }) => {
		const restorePending = markSubmitPending(formElement, submitter);
		return async ({ result, update }) => {
			try {
				restorePending();
				await update();
				const formId = formElement.dataset.formId ?? '';
				if (result.type === 'failure' && typeof result.data?.error === 'string') {
					inlineErrors[formId] = result.data.error;
					flashState.show(result.data.error, 'error');
					return;
				}
				if (result.type === 'success' && result.data && typeof result.data.message === 'string') {
					delete inlineErrors[formId];
					flashState.show(result.data.message, 'success');
				}
			} finally {
				restorePending();
			}
		};
	};

	function activityFor(activityId: string) {
		return data.activities.find((activity) => activity.id === activityId);
	}

</script>

<svelte:head>
	<title>Recommendations | HabitLoop</title>
</svelte:head>

<div class="page-header">
	<div>
		<h1>A little <span class="gradient-word">nudge</span></h1>
		<p>Thoughtful ideas to make your habits fit your day.</p>
	</div>
	<a class="btn btn-primary" href="/dashboard">Log a habit</a>
</div>

<section aria-labelledby="pending-heading">
	<div class="section-heading">
		<div><h2 id="pending-heading">Ideas for you</h2><p>Suggestions based on your recent activity.</p></div>
		<span class="badge badge-warning">{groups.pending.length} new</span>
	</div>
	{#if groups.pending.length === 0}
		<div class="empty recommendation-empty">
			<span class="empty-blob" aria-hidden="true">✦</span>
			<h3>No new ideas right now</h3>
			<p>Keep logging and we’ll spot patterns ✨</p>
			<a class="btn btn-primary" href="/dashboard">Go to your habits</a>
		</div>
	{:else}
		<div class="recommendation-grid">
			{#each groups.pending as recommendation (recommendation.id)}
				{@const activity = activityFor(recommendation.activityId)}
				<article class={`card pastel-${pastelFor(recommendation.activityId)} recommendation`}>
					<span class="badge recommendation-type">For your {recommendation.type === 'TIMING' ? 'timing' : 'routine'}</span>
					<h3>
						{#if recommendation.type === 'TIMING'}
							<span aria-hidden="true">⏰</span> Better time for <strong>{activity?.name ?? 'your habit'}</strong>
						{:else}
							<span aria-hidden="true">📅</span> Adjust frequency for <strong>{activity?.name ?? 'your habit'}</strong>
						{/if}
					</h3>
					<p class="reason">{recommendation.reason}</p>
					<div class="confidence-row">
						<span>Confidence</span><strong>{confidencePercent(recommendation.confidence)}%</strong>
					</div>
					<div class="confidence-meter" role="meter" aria-label="Recommendation confidence" aria-valuemin="0" aria-valuemax="100" aria-valuenow={confidencePercent(recommendation.confidence)}>
						<span style={`--confidence: ${Math.max(0, Math.min(100, confidencePercent(recommendation.confidence)))}%`}></span>
					</div>
					<div class="change-line">
						<span class="change-chip">{activity ? formatSchedule(activity) : 'Current schedule'}</span>
						<span class="change-arrow" aria-hidden="true">→</span>
						<span class="change-chip proposed">{formatSchedule(recommendation.proposed)}</span>
					</div>
					<div class="actions">
						<form method="POST" action="?/accept" data-form-id={`accept-${recommendation.id}`} use:enhance={enhanceRecommendations}>
							<input type="hidden" name="recommendationId" value={recommendation.id} />
							<button class="btn btn-primary" type="submit">Accept</button>
							{#if inlineErrors[`accept-${recommendation.id}`]}<p class="field-error" role="alert">{inlineErrors[`accept-${recommendation.id}`]}</p>{/if}
						</form>
						<form method="POST" action="?/dismiss" data-form-id={`dismiss-${recommendation.id}`} use:enhance={enhanceRecommendations}>
							<input type="hidden" name="recommendationId" value={recommendation.id} />
							<button class="btn btn-ghost" type="submit">Dismiss</button>
							{#if inlineErrors[`dismiss-${recommendation.id}`]}<p class="field-error" role="alert">{inlineErrors[`dismiss-${recommendation.id}`]}</p>{/if}
						</form>
					</div>
				</article>
			{/each}
		</div>
	{/if}
</section>

<p class="rules-note"><span aria-hidden="true">✦</span> How we pick these: simple rules from your logs.</p>

{#if groups.accepted.length + groups.dismissed.length > 0}
	<details class="history">
		<summary>Past ideas <span class="badge badge-muted">{groups.accepted.length + groups.dismissed.length}</span></summary>
		<div class="history-list">
			{#each groups.accepted as recommendation (recommendation.id)}
				{@const activity = activityFor(recommendation.activityId)}
				<div class={`history-item card pastel-${pastelFor(recommendation.activityId)}`}>
					<div><strong>{activity?.name ?? 'Habit'} · {recommendation.type.toLowerCase()}</strong><span>{recommendation.reason}</span></div>
					<span class="badge badge-success">Accepted</span>
				</div>
			{/each}
			{#each groups.dismissed as recommendation (recommendation.id)}
				{@const activity = activityFor(recommendation.activityId)}
				<div class={`history-item card pastel-${pastelFor(recommendation.activityId)}`}>
					<div><strong>{activity?.name ?? 'Habit'} · {recommendation.type.toLowerCase()}</strong><span>{recommendation.reason}</span></div>
					<span class="badge badge-muted">Dismissed</span>
				</div>
			{/each}
		</div>
	</details>
{/if}

<style>
	.page-header { align-items: center; }
	.page-header h1 { margin-bottom: 0.4rem; }
	.section-heading { display: flex; align-items: center; justify-content: space-between; gap: 1rem; margin-bottom: 0.85rem; }
	.section-heading h2, .section-heading p { margin: 0; }
	.section-heading p { color: var(--hl-muted); font-size: 0.88rem; }
	.recommendation-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 20rem), 1fr)); gap: 1rem; }
	.recommendation { overflow-wrap: anywhere; }
	.recommendation-type { border: 1px solid var(--hl-primary); background: var(--hl-primary-gradient); color: var(--hl-text); }
	.recommendation h3 { margin: 0.7rem 0 0.4rem; }
	.reason { color: var(--hl-muted); }
	.confidence-row { display: flex; justify-content: space-between; color: var(--hl-muted); font-size: 0.85rem; }
	.confidence-row strong { color: var(--hl-text); }
	.confidence-meter { height: 0.6rem; overflow: hidden; border-radius: 999px; background: rgb(255 122 89 / 18%); }
	.confidence-meter span { display: block; width: var(--confidence); height: 100%; border-radius: inherit; background: var(--hl-primary-gradient); }
	.change-line { display: flex; align-items: center; flex-wrap: wrap; gap: 0.4rem; margin-top: 1rem; }
	.change-chip { max-width: 100%; padding: 0.35rem 0.65rem; border-radius: 999px; background: rgb(255 255 255 / 38%); color: var(--hl-muted); font-size: 0.78rem; overflow-wrap: anywhere; }
	.change-chip.proposed { background: var(--hl-mint); color: var(--hl-mint-strong); font-weight: 700; }
	.change-arrow { color: var(--hl-primary-strong); font-weight: 800; }
	.actions { display: flex; flex-wrap: wrap; gap: 0.5rem; margin-top: 1rem; }
	.actions form { display: inline-flex; }
	.rules-note { display: flex; align-items: center; gap: 0.45rem; margin: 1.2rem 0 1.5rem; color: var(--hl-muted); font-size: 0.85rem; }
	.rules-note span { color: var(--hl-primary); }
	.history { padding: 1rem; border: 2px solid var(--hl-peach-border); border-radius: var(--hl-radius-card); background: var(--hl-peach); }
	.history summary { display: flex; align-items: center; gap: 0.6rem; cursor: pointer; font-family: 'Bricolage Grotesque Variable', sans-serif; font-size: 1.1rem; font-weight: 700; }
	.history-list { display: grid; gap: 0.55rem; margin-top: 0.8rem; }
	.history-item { display: flex; align-items: center; justify-content: space-between; gap: 0.8rem; padding: 0.75rem; box-shadow: none; }
	.history-item > div { display: grid; min-width: 0; }
	.history-item > div span { color: var(--hl-muted); font-size: 0.8rem; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
	.recommendation-empty { justify-items: center; text-align: center; }
	@media (max-width: 640px) {
		.page-header { align-items: flex-start; }
		.page-header .btn { flex: 0 0 auto; min-height: 42px; padding-inline: 0.75rem; }
		.history-item { align-items: flex-start; flex-wrap: wrap; }
	}
</style>
