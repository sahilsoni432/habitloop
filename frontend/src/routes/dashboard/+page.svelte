<script lang="ts">
	import { invalidateAll } from '$app/navigation';
	import type { PageProps } from './$types';
	import type { ChartDatum } from '$lib/wc/hl-chart-widget';

	let { data: _data }: PageProps = $props();
	const weeklyActivity: ChartDatum[] = [
		{ label: 'Mon', value: 2 },
		{ label: 'Tue', value: 3 },
		{ label: 'Wed', value: 1 },
		{ label: 'Thu', value: 4 },
		{ label: 'Fri', value: 2 },
		{ label: 'Sat', value: 3 },
		{ label: 'Sun', value: 1 }
	];

	function refresh() {
		void invalidateAll();
	}

	$effect(() => {
		const interval = setInterval(refresh, 10_000);
		return () => clearInterval(interval);
	});
</script>

<svelte:head>
	<title>Dashboard | HabitLoop</title>
</svelte:head>

<h1>Dashboard</h1>
<p>Your habit progress at a glance.</p>

<section class="widgets" aria-label="Habit overview">
	<hl-activity-summary
		heading="Today's activity"
		completed={0}
		target={0}
		streak={0}
		onactivity-log={refresh}
	></hl-activity-summary>
	<hl-challenge-card
		challenge-id="featured"
		title="Start a community challenge"
		description="Build a consistent routine with your community."
		participants={0}
		onchallenge-join={refresh}
	></hl-challenge-card>
	<hl-partner-tile
		partner-id="wearable"
		name="Connect a wearable"
		connected={false}
		onpartner-connect={refresh}
	></hl-partner-tile>
	<hl-chart-widget title="This week's activity" data={weeklyActivity} onchart-select={refresh}
	></hl-chart-widget>
</section>

<style>
	.widgets {
		display: grid;
		grid-template-columns: repeat(auto-fit, minmax(16rem, 1fr));
		gap: 1rem;
		margin-top: 1.5rem;
	}
</style>
