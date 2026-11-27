<script lang="ts">
	import { onMount } from 'svelte';
	import { popover } from '$lib/popover';

	interface Props {
		label: string;
		confirmLabel?: string;
		cancelLabel?: string;
		variant?: 'danger' | 'secondary';
		size?: 'small' | 'normal';
		type?: 'button' | 'submit';
	}

	let {
		label,
		confirmLabel = 'Sure? Yes',
		cancelLabel = 'Cancel',
		variant = 'danger',
		size = 'small',
		type = 'submit'
	}: Props = $props();
	let confirming = $state(false);
	let trigger = $state<HTMLButtonElement>();

	onMount(() => {
		const form = trigger?.form;
		if (!form) return;
		const resetConfirmation = () => (confirming = false);
		form.addEventListener('habitloop:action-complete', resetConfirmation);
		return () => form.removeEventListener('habitloop:action-complete', resetConfirmation);
	});

	function cancel() {
		confirming = false;
		const menu = trigger?.closest('details');
		if (menu) {
			menu.open = false;
			menu.querySelector('summary')?.focus();
		} else {
			trigger?.focus();
		}
	}
</script>

<div
	class="confirm-control"
	use:popover={{ open: confirming, onClose: () => (confirming = false), trigger }}
>
	<button
		bind:this={trigger}
		class={`btn btn-${variant} ${size === 'small' ? 'btn-sm' : ''}`}
		type="button"
		aria-expanded={confirming}
		onclick={() => (confirming = !confirming)}
	>{label}</button>
	{#if confirming}
		<div class="confirm-popover">
			<strong>Are you sure?</strong>
			<div class="confirm-actions">
				<button class={`btn btn-${variant} ${size === 'small' ? 'btn-sm' : ''} confirm-yes`} {type}>
					{confirmLabel}
				</button>
				<button class="btn btn-ghost btn-sm" type="button" onclick={cancel}>{cancelLabel}</button>
			</div>
		</div>
	{/if}
</div>

<style>
	.confirm-control { position: relative; }
	.confirm-popover {
		position: absolute;
		z-index: 1000;
		right: 0;
		bottom: calc(100% + 0.4rem);
		display: grid;
		min-width: 13rem;
		gap: 0.55rem;
		padding: 0.7rem;
		border: 2px solid var(--hl-peach-border);
		border-radius: var(--hl-radius-control);
		background: var(--hl-peach-soft);
		box-shadow: var(--hl-shadow);
	}
	.confirm-actions { display: flex; flex-wrap: wrap; gap: 0.35rem; }
	.confirm-yes { white-space: nowrap; }
	.confirm-actions :global(.btn) { flex: 1 1 auto; }
	@media (max-width: 400px) {
		.confirm-popover { right: -0.5rem; min-width: min(13rem, calc(100vw - 2rem)); }
	}
</style>
