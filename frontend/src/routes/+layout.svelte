<script lang="ts">
	import { onMount } from 'svelte';
	import { afterNavigate } from '$app/navigation';
	import { page } from '$app/state';
	import { enhance } from '$app/forms';
	import type { LayoutProps } from './$types';
	import { flashState } from '$lib/state/flash.svelte';
	import { sessionState } from '$lib/state/session.svelte';
	import { pastelFor } from '$lib/pastel';
	import Flash from '$lib/components/Flash.svelte';
	import '@fontsource-variable/inter';
	import '@fontsource-variable/bricolage-grotesque';
	import '../app.css';

	let { data, children }: LayoutProps = $props();
	const onOnboarding = $derived(page.url.pathname.startsWith('/onboarding'));
	const onAbout = $derived(page.url.pathname === '/about');

	function initials(name: string): string {
		const words = name.trim().split(/\s+/).filter(Boolean);
		return words.length
			? words.slice(0, 2).map((word) => Array.from(word)[0]?.toLocaleUpperCase() ?? '').join('')
			: 'HL';
	}

	$effect(() => {
		sessionState.set(data.session);
	});

	afterNavigate(() => flashState.clear());

	onMount(() => {
		void import('$lib/wc/register');
	});
</script>

<svelte:head>
	<title>HabitLoop</title>
	<meta name="description" content="Build healthy habits together with HabitLoop." />
</svelte:head>

{#if !onOnboarding}
	<header class="shell-header">
		<div class="header-inner">
			<a
				class="brand"
				href={data.session ? '/dashboard' : '/about'}
				aria-label={data.session ? 'HabitLoop dashboard' : 'HabitLoop guide'}
			>
				<span class="brand-mark" aria-hidden="true">
					<svg viewBox="0 0 32 32" fill="none" stroke="currentColor" stroke-width="2.4">
						<path d="M25.5 11A10.5 10.5 0 0 0 7 7.5L5 10" />
						<path d="M5 5v5h5M6.5 21A10.5 10.5 0 0 0 25 24.5l2-2" />
						<path d="M27 27v-5h-5" />
					</svg>
				</span>
				<span>HabitLoop</span>
			</a>

			{#if data.session}
				<nav class="main-nav" aria-label="Main navigation">
				<a
					href="/dashboard"
					class:active={page.url.pathname === '/dashboard'}
					aria-current={page.url.pathname === '/dashboard' ? 'page' : undefined}
				>
					<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
						<path d="M3 3h8v8H3zM13 3h8v5h-8zM13 10h8v11h-8zM3 13h8v8H3z" />
					</svg>
					Dashboard
				</a>
				<a
					href="/challenges"
					class:active={page.url.pathname === '/challenges'}
					aria-current={page.url.pathname === '/challenges' ? 'page' : undefined}
				>
					<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
						<path d="m12 3 8 4v5c0 4.5-3.1 8-8 9-4.9-1-8-4.5-8-9V7l8-4Z" />
						<path d="m9 12 2 2 4-4" />
					</svg>
					Challenges
				</a>
				<a
					href="/integrations"
					class:active={page.url.pathname === '/integrations'}
					aria-current={page.url.pathname === '/integrations' ? 'page' : undefined}
				>
					<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
						<path d="M8 7h3v10H8a5 5 0 0 1 0-10ZM16 7h-3v10h3a5 5 0 0 0 0-10ZM9 12h6" />
					</svg>
					Integrations
				</a>
				<a
					href="/recommendations"
					class:active={page.url.pathname === '/recommendations'}
					aria-current={page.url.pathname === '/recommendations' ? 'page' : undefined}
				>
					<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
						<path d="M9 18h6m-5 3h4m-2-18a7 7 0 0 0-4 12.7c.8.6 1 1.3 1 2.3h6c0-1 .2-1.7 1-2.3A7 7 0 0 0 12 3Z" />
					</svg>
					Recommendations
				</a>
				<a
					href="/about"
					class:active={page.url.pathname === '/about'}
					aria-current={page.url.pathname === '/about' ? 'page' : undefined}
				>
					Guide
				</a>
				</nav>
				<a class="guide-mobile" href="/about" aria-label="Guide">?</a>
			{:else if onAbout}
				<a class="signed-out-guide" href="/about" aria-current="page">Guide</a>
			{/if}

			<div class="account">
				{#if data.session}
					<div class="account-meta" aria-label="Signed-in account">
						<span
							class={`avatar pastel-${pastelFor(data.session.userId)}`}
							aria-hidden="true"
						>{initials(data.profile?.displayName ?? '')}</span>
						<strong class="display-name" title={data.profile?.email ?? undefined}>
							{data.profile?.displayName || 'Your account'}
						</strong>
					</div>
					<form method="POST" action="/onboarding?/logout" use:enhance>
						<button class="btn btn-ghost btn-sm" type="submit">Log out</button>
					</form>
				{:else if onAbout}
					<a class="btn btn-ghost btn-sm" href="/onboarding">Log in</a>
					<a class="btn btn-primary btn-sm" href="/onboarding?mode=signup">Sign up</a>
				{/if}
			</div>
		</div>
	</header>
	{#if data.session}
		<nav class="mobile-tabs" aria-label="Main navigation">
		<a
			href="/dashboard"
			class:active={page.url.pathname.startsWith('/dashboard')}
			aria-current={page.url.pathname.startsWith('/dashboard') ? 'page' : undefined}
		>
			<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
				<path d="M3 3h8v8H3zM13 3h8v5h-8zM13 10h8v11h-8zM3 13h8v8H3z" />
			</svg>
			<span>Home</span>
		</a>
		<a
			href="/challenges"
			class:active={page.url.pathname.startsWith('/challenges')}
			aria-current={page.url.pathname.startsWith('/challenges') ? 'page' : undefined}
		>
			<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
				<path d="m12 3 8 4v5c0 4.5-3.1 8-8 9-4.9-1-8-4.5-8-9V7l8-4Z" />
				<path d="m9 12 2 2 4-4" />
			</svg>
			<span>Challenges</span>
		</a>
		<a
			href="/integrations"
			class:active={page.url.pathname.startsWith('/integrations')}
			aria-current={page.url.pathname.startsWith('/integrations') ? 'page' : undefined}
		>
			<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
				<path d="M8 7h3v10H8a5 5 0 0 1 0-10ZM16 7h-3v10h3a5 5 0 0 0 0-10ZM9 12h6" />
			</svg>
			<span>Devices</span>
		</a>
		<a
			href="/recommendations"
			class:active={page.url.pathname.startsWith('/recommendations')}
			aria-current={page.url.pathname.startsWith('/recommendations') ? 'page' : undefined}
		>
			<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
				<path d="M9 18h6m-5 3h4m-2-18a7 7 0 0 0-4 12.7c.8.6 1 1.3 1 2.3h6c0-1 .2-1.7 1-2.3A7 7 0 0 0 12 3Z" />
			</svg>
			<span>Ideas</span>
		</a>
		</nav>
	{/if}
{/if}

<main class="app-main" class:with-mobile-tabs={!onOnboarding && Boolean(data.session)}>
	{@render children()}
</main>
<Flash />

<style>
	.shell-header {
		position: sticky;
		z-index: 10;
		top: 0;
		border-bottom: 1px solid rgb(255 217 204 / 82%);
		background: rgb(255 233 225 / 86%);
		backdrop-filter: blur(16px);
	}

	.header-inner {
		display: flex;
		width: min(100% - 48px, 1120px);
		min-height: 72px;
		align-items: center;
		gap: var(--hl-space-6);
		margin: 0 auto;
	}

	.brand {
		display: inline-flex;
		flex: 0 0 auto;
		align-items: center;
		gap: var(--hl-space-2);
		color: var(--hl-text);
		font-size: var(--hl-font-size-lg);
		font-weight: 750;
		text-decoration: none;
	}

	.brand-mark {
		display: grid;
		width: 2rem;
		height: 2rem;
		place-items: center;
		border-radius: 11px;
		background: var(--hl-primary-gradient);
		color: var(--hl-text);
		box-shadow: 0 4px 10px rgb(255 122 89 / 24%);
	}

	.brand-mark svg {
		width: 1.45rem;
		height: 1.45rem;
	}

	.main-nav {
		display: flex;
		flex: 1 1 auto;
		align-items: center;
		gap: var(--hl-space-1);
		overflow-x: auto;
		scrollbar-width: thin;
	}

	.main-nav a {
		display: inline-flex;
		flex: 0 0 auto;
		align-items: center;
		gap: var(--hl-space-2);
		padding: var(--hl-space-2) var(--hl-space-3);
		border-radius: 999px;
		color: var(--hl-muted);
		font-size: var(--hl-font-size-sm);
		font-weight: 600;
		text-decoration: none;
		white-space: nowrap;
	}

	.main-nav a:hover,
	.main-nav a.active {
		background: var(--hl-primary-soft);
		color: var(--hl-primary-strong);
	}

	.main-nav svg {
		width: 1.1rem;
		height: 1.1rem;
	}

	.signed-out-guide {
		display: inline-flex;
		flex: 0 0 auto;
		align-items: center;
		padding: var(--hl-space-2) var(--hl-space-3);
		border-radius: 999px;
		color: var(--hl-primary-strong);
		font-size: var(--hl-font-size-sm);
		font-weight: 700;
		text-decoration: none;
	}

	.signed-out-guide:hover {
		background: var(--hl-primary-soft);
	}

	.guide-mobile {
		display: none;
	}

	.account {
		display: flex;
		flex: 0 0 auto;
		align-items: center;
		gap: var(--hl-space-2);
	}

	.account-meta {
		display: flex;
		align-items: center;
		gap: var(--hl-space-2);
		min-width: 0;
	}

	.display-name {
		max-width: 10rem;
		overflow: hidden;
		color: var(--hl-text);
		font-size: var(--hl-font-size-sm);
		text-overflow: ellipsis;
		white-space: nowrap;
	}

	.avatar {
		display: grid;
		width: 32px;
		height: 32px;
		flex: 0 0 32px;
		place-items: center;
		border-radius: 50%;
		font-size: 0.75rem;
		font-weight: 750;
	}

	.account form {
		margin: 0;
	}

	.app-main {
		width: min(100% - 48px, 1120px);
		min-height: calc(100vh - 72px);
		margin: 0 auto;
		padding: var(--hl-space-8) 0 var(--hl-space-12);
	}

	.mobile-tabs {
		display: none;
	}

	@media (max-width: 800px) {
		.header-inner {
			width: min(100% - 32px, 1120px);
			flex-wrap: wrap;
			gap: var(--hl-space-2) var(--hl-space-4);
			padding: var(--hl-space-2) 0;
		}

		.main-nav {
			order: 1;
			flex-basis: 100%;
		}

		.account {
			margin-left: auto;
		}

		.app-main {
			width: min(100% - 32px, 1120px);
			padding-top: var(--hl-space-6);
		}
	}

	@media (max-width: 640px) {
		.header-inner {
			width: min(100% - 32px, 1120px);
			min-height: 64px;
			flex-wrap: nowrap;
			gap: var(--hl-space-2);
			padding: var(--hl-space-2) 0;
		}

		.main-nav {
			display: none;
		}

		.guide-mobile {
			display: grid;
			width: 2.5rem;
			height: 2.5rem;
			flex: 0 0 2.5rem;
			place-items: center;
			border: 2px solid var(--hl-peach-border);
			border-radius: 50%;
			background: var(--hl-peach);
			color: var(--hl-peach-strong);
			font-size: 1.2rem;
			font-weight: 800;
			text-decoration: none;
		}

		.account {
			margin-left: auto;
		}

		.display-name {
			max-width: min(20vw, 6rem);
		}

		.mobile-tabs {
			position: fixed;
			z-index: 20;
			right: 0;
			bottom: 0;
			left: 0;
			display: grid;
			grid-template-columns: repeat(4, minmax(0, 1fr));
			gap: var(--hl-space-1);
			padding: var(--hl-space-2) var(--hl-space-3) calc(var(--hl-space-2) + env(safe-area-inset-bottom));
			border-top: 1px solid rgb(255 217 204 / 88%);
			background: rgb(255 233 225 / 92%);
			backdrop-filter: blur(18px);
		}

		.mobile-tabs a {
			display: flex;
			min-width: 0;
			min-height: 3.25rem;
			flex-direction: column;
			align-items: center;
			justify-content: center;
			gap: 2px;
			border-radius: 999px;
			color: var(--hl-muted);
			font-size: 0.68rem;
			font-weight: 650;
			text-decoration: none;
		}

		.mobile-tabs a.active {
			background: var(--hl-primary-soft);
			color: var(--hl-primary-strong);
		}

		.mobile-tabs svg {
			width: 1.25rem;
			height: 1.25rem;
		}

		.app-main.with-mobile-tabs {
			padding-bottom: calc(80px + env(safe-area-inset-bottom));
		}
	}

	@media (max-width: 400px) {
		.header-inner {
			gap: var(--hl-space-1);
		}

		.account {
			gap: var(--hl-space-1);
		}

		.account .btn {
			padding-inline: var(--hl-space-2);
		}

		.display-name {
			display: none;
		}
	}

	@media (max-width: 400px) {
		.display-name {
			display: none;
		}
	}
</style>
