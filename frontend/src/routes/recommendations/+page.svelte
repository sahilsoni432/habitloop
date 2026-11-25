<script lang="ts">
	import { enhance } from '$app/forms';
	import type { SubmitFunction } from '@sveltejs/kit';
	import type { PageProps } from './$types';
	import { confidencePercent, formatSchedule, groupRecommendations } from '$lib/community';
	import { dashboardState } from '$lib/state/dashboard.svelte';

	let { data, form }: PageProps = $props();
	const groups = $derived(groupRecommendations(data.recommendations));
	const sections = [
		{ key: 'pending', title: 'Pending' },
		{ key: 'accepted', title: 'Accepted' },
		{ key: 'dismissed', title: 'Dismissed' }
	] as const;

	const enhanceRecommendations: SubmitFunction = () => async ({ result, update }) => {
		await update();
		if (result.type === 'success' && result.data && typeof result.data.message === 'string') {
			dashboardState.flash(result.data.message);
		}
	};

	function activityFor(activityId: string) {
		return data.activities.find((activity) => activity.id === activityId);
	}
</script>

<svelte:head>
	<title>Recommendations | HabitLoop</title>
</svelte:head>

<h1>Recommendations</h1>
<p>Personalized ideas to help your habits fit your routine.</p>

{#if dashboardState.flashMessages.length > 0}
	<p class="notice" role="status" aria-live="polite">{dashboardState.flashMessages[0]}</p>
{/if}
{#if form?.error}
	<p class="error" role="alert">{form.error}</p>
{/if}

{#each sections as group (group.key)}
	{@const recommendations = groups[group.key]}
	<section aria-labelledby={`${group.key}-heading`}>
		<h2 id={`${group.key}-heading`}>{group.title}</h2>
		{#if recommendations.length === 0}
			<p>No {group.title.toLowerCase()} recommendations.</p>
		{:else}
			<div class="recommendation-grid">
				{#each recommendations as recommendation (recommendation.id)}
					{@const activity = activityFor(recommendation.activityId)}
					<article class="recommendation">
						<h3>{recommendation.type} recommendation</h3>
						<p>{recommendation.reason}</p>
						<dl>
							<div><dt>Confidence</dt><dd>{confidencePercent(recommendation.confidence)}%</dd></div>
							<div><dt>Status</dt><dd>{recommendation.status}</dd></div>
							<div>
								<dt>Current schedule</dt>
								<dd>
									{#if activity}
										{formatSchedule(activity)}
									{:else}
										Current activity schedule unavailable.
									{/if}
								</dd>
							</div>
							<div>
								<dt>Proposed schedule</dt>
								<dd>{formatSchedule(recommendation.proposed)}</dd>
							</div>
						</dl>
						{#if recommendation.status === 'PENDING'}
							<div class="actions">
								<form method="POST" action="?/accept" use:enhance={enhanceRecommendations}>
									<input type="hidden" name="recommendationId" value={recommendation.id} />
									<button type="submit">Accept</button>
								</form>
								<form method="POST" action="?/dismiss" use:enhance={enhanceRecommendations}>
									<input type="hidden" name="recommendationId" value={recommendation.id} />
									<button type="submit" class="secondary">Dismiss</button>
								</form>
							</div>
						{/if}
					</article>
				{/each}
			</div>
		{/if}
	</section>
{/each}

<style>
	.recommendation-grid {
		display: grid;
		grid-template-columns: repeat(auto-fit, minmax(18rem, 1fr));
		gap: 1rem;
	}

	.recommendation {
		border: 1px solid #d5deeb;
		border-radius: 0.75rem;
		background: white;
		padding: 1rem;
		overflow-wrap: anywhere;
	}

	h3 {
		margin-top: 0;
	}

	dl {
		display: grid;
		gap: 0.6rem;
	}

	dl > div {
		display: grid;
		grid-template-columns: minmax(8rem, 0.7fr) 1.3fr;
		gap: 0.5rem;
	}

	dt {
		font-weight: 600;
	}

	dd {
		margin: 0;
	}

	.actions {
		display: flex;
		flex-wrap: wrap;
		gap: 0.5rem;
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
