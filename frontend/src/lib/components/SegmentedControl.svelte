<script lang="ts">
	export interface SegmentOption {
		value: string;
		label: string;
	}

	interface Props {
		name: string;
		label: string;
		options: readonly SegmentOption[];
		value?: string;
		required?: boolean;
	}

	let {
		name,
		label,
		options,
		value = $bindable(options[0]?.value ?? ''),
		required = true
	}: Props = $props();

	const selectedIndex = $derived(Math.max(0, options.findIndex((option) => option.value === value)));
</script>

<fieldset class="segmented-control">
	<legend>{label}</legend>
	<div
		class="segment-track"
		style={`--segment-count: ${options.length}; --active-index: ${selectedIndex}`}
	>
		<span class="segment-highlight" aria-hidden="true"></span>
		{#each options as option (option.value)}
			<label class="segment-option">
				<input
					type="radio"
					name={name}
					value={option.value}
					checked={value === option.value}
					required={required}
					onchange={() => (value = option.value)}
				/>
				<span class="segment-label">{option.label}</span>
			</label>
		{/each}
	</div>
</fieldset>

<style>
	.segmented-control {
		min-width: 0;
		margin: 0;
		padding: 0;
		border: 0;
	}

	legend {
		margin-bottom: var(--hl-space-2);
		font-weight: 600;
	}

	.segment-track {
		position: relative;
		display: grid;
		min-height: 48px;
		grid-template-columns: repeat(var(--segment-count), minmax(0, 1fr));
		align-items: stretch;
		padding: 4px;
		border: 2px solid var(--hl-control-border);
		border-radius: 999px;
		background: var(--hl-control-tint);
		isolation: isolate;
	}

	.segment-highlight {
		position: absolute;
		z-index: -1;
		top: 4px;
		bottom: 4px;
		left: 4px;
		width: calc((100% - 8px) / var(--segment-count));
		transform: translateX(calc(var(--active-index) * 100%));
		border-radius: 999px;
		background: var(--hl-primary-gradient);
		box-shadow: 0 2px 10px rgb(255 122 89 / 24%);
		transition: transform 280ms cubic-bezier(0.2, 1.3, 0.4, 1);
	}

	.segment-option {
		position: relative;
		display: grid;
		min-width: 0;
		place-items: center;
		cursor: pointer;
	}

	.segment-option input {
		position: absolute;
		width: 1px;
		height: 1px;
		overflow: hidden;
		opacity: 0;
	}

	.segment-label {
		display: grid;
		min-height: 36px;
		place-items: center;
		padding: 0 var(--hl-space-2);
		border-radius: 999px;
		color: var(--hl-muted);
		font-size: var(--hl-font-size-sm);
		font-weight: 650;
		text-align: center;
		transition: color 160ms ease;
	}

	.segment-option input:checked + .segment-label {
		color: var(--hl-text);
		font-weight: 750;
	}

	.segment-option input:focus-visible + .segment-label {
		outline: 3px solid var(--hl-primary);
		outline-offset: 1px;
	}

	@media (prefers-reduced-motion: reduce) {
		.segment-highlight,
		.segment-label {
			transition: none;
		}
	}
</style>
