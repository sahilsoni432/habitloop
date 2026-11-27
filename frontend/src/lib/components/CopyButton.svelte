<script lang="ts">
	interface Props {
		text: string;
		label?: string;
	}

	let { text, label = 'Copy' }: Props = $props();
	let copied = $state(false);
	let error = $state('');
	let resetTimer: ReturnType<typeof setTimeout> | undefined;

	async function copyText() {
		error = '';
		try {
			await navigator.clipboard.writeText(text);
			copied = true;
			if (resetTimer) clearTimeout(resetTimer);
			resetTimer = setTimeout(() => (copied = false), 1800);
		} catch {
			copied = false;
			error = 'Copy failed. Select the text and copy it manually.';
		}
	}
</script>

<button class="btn btn-secondary btn-sm" type="button" onclick={copyText}>
	{copied ? 'Copied ✓' : label}
</button>
{#if error}
	<span class="copy-error" role="status">{error}</span>
{/if}

<style>
	.copy-error {
		display: block;
		color: var(--hl-danger);
		font-size: var(--hl-font-size-sm);
	}
</style>
