<script lang="ts">
	import { onMount } from 'svelte';
	import { flashState } from '$lib/state/flash.svelte';
	const timers = new Map<number, ReturnType<typeof setTimeout>>();

	$effect(() => {
		const activeIds = new Set(flashState.toasts.map((toast) => toast.id));
		for (const toast of flashState.toasts) {
			if (timers.has(toast.id)) continue;
			timers.set(toast.id, setTimeout(() => flashState.clear(toast.id), 4000));
		}
		for (const [id, timer] of timers) {
			if (activeIds.has(id)) continue;
			clearTimeout(timer);
			timers.delete(id);
		}
	});

	onMount(() => () => {
		for (const timer of timers.values()) clearTimeout(timer);
		timers.clear();
	});
</script>

{#if flashState.toasts.length > 0}
	<div class="toast-stack" aria-label="Notifications">
		{#each flashState.toasts as toast (toast.id)}
	<div
		class="toast alert alert-{toast.kind}"
		role={toast.kind === 'error' ? 'alert' : 'status'}
		aria-live={toast.kind === 'error' ? 'assertive' : 'polite'}
		aria-atomic="true"
	>
		<span>{toast.message}</span>
		<button
			class="btn btn-ghost btn-sm dismiss"
			type="button"
			aria-label="Dismiss message"
			onclick={() => flashState.clear(toast.id)}
		>
			<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
				<path d="m18 6-12 12M6 6l12 12" />
			</svg>
		</button>
	</div>
		{/each}
	</div>
{/if}

<style>
	.toast-stack {
		position: fixed;
		z-index: 1200;
		right: max(1rem, env(safe-area-inset-right));
		bottom: max(1rem, env(safe-area-inset-bottom));
		display: grid;
		gap: 0.6rem;
		width: min(28rem, calc(100vw - 2rem));
		pointer-events: none;
	}

	.toast {
		align-items: center;
		margin: 0;
		box-shadow: var(--hl-shadow);
		pointer-events: auto;
	}

	.dismiss {
		flex: 0 0 auto;
		min-width: 2rem;
		padding: var(--hl-space-1);
		color: inherit;
	}

	svg {
		width: 1rem;
		height: 1rem;
	}

	@media (max-width: 640px) {
		.toast-stack {
			right: 1rem;
			bottom: calc(5.5rem + env(safe-area-inset-bottom));
			left: 1rem;
			width: auto;
		}
	}
</style>
