<script lang="ts">
	import { onMount } from 'svelte';
	import { page } from '$app/state';
	import { enhance } from '$app/forms';
	import type { LayoutProps } from './$types';
	import { sessionState } from '$lib/state/session.svelte';

	let { data, children }: LayoutProps = $props();

	$effect(() => {
		sessionState.set(data.session);
	});

	onMount(() => {
		void import('$lib/wc/register');
	});
</script>

<svelte:head>
	<title>HabitLoop</title>
	<meta name="description" content="Build healthy habits together with HabitLoop." />
</svelte:head>

{#if !page.url.pathname.startsWith('/onboarding')}
	<header>
		<a class="brand" href="/dashboard">HabitLoop</a>
		<nav aria-label="Main navigation">
			<a href="/dashboard">Dashboard</a>
			<a href="/challenges">Challenges</a>
			<a href="/integrations">Integrations</a>
			<a href="/recommendations">Recommendations</a>
		</nav>
		<form method="POST" action="/onboarding?/logout" use:enhance>
			<button type="submit">Logout</button>
		</form>
	</header>
{/if}

<main>
	{@render children()}
</main>

<style>
	:global(*) {
		box-sizing: border-box;
	}

	:global(body) {
		margin: 0;
		background: #f5f7fb;
		color: #203047;
		font-family: system-ui, sans-serif;
	}

	header {
		display: flex;
		align-items: center;
		gap: 1.5rem;
		padding: 1rem max(1.5rem, calc((100% - 72rem) / 2));
		background: white;
		border-bottom: 1px solid #d5deeb;
	}

	.brand {
		font-weight: 700;
		font-size: 1.2rem;
		color: #203047;
		text-decoration: none;
	}

	nav {
		display: flex;
		flex: 1;
		flex-wrap: wrap;
		gap: 1rem;
	}

	nav a {
		color: #203047;
	}

	button {
		border: 1px solid #3c72bd;
		border-radius: 0.4rem;
		background: #3c72bd;
		color: white;
		cursor: pointer;
		padding: 0.5rem 0.75rem;
	}

	main {
		max-width: 72rem;
		margin: 0 auto;
		padding: 2rem 1.5rem;
	}

	@media (max-width: 640px) {
		header {
			align-items: flex-start;
			flex-wrap: wrap;
		}

		nav {
			order: 1;
			flex-basis: 100%;
		}
	}
</style>
