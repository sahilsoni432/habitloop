<script lang="ts">
	import { DAY_PRESETS, daysForPreset, matchesDayPreset } from '$lib/day-picker';

	interface Props {
		name?: string;
		value?: number[];
	}

	let { name = 'daysOfWeek', value = $bindable<number[]>([]) }: Props = $props();

	const days = [
		{ value: 1, label: 'Monday', short: 'M', pastel: 'lilac' },
		{ value: 2, label: 'Tuesday', short: 'T', pastel: 'pink' },
		{ value: 3, label: 'Wednesday', short: 'W', pastel: 'mint' },
		{ value: 4, label: 'Thursday', short: 'T', pastel: 'peach' },
		{ value: 5, label: 'Friday', short: 'F', pastel: 'sky' },
		{ value: 6, label: 'Saturday', short: 'S', pastel: 'lemon' },
		{ value: 7, label: 'Sunday', short: 'S', pastel: 'lilac' }
	] as const;

	function updateDay(day: number, checked: boolean) {
		value = checked
			? [...new Set([...value, day])].sort((left, right) => left - right)
			: value.filter((selected) => selected !== day);
	}
</script>

<fieldset class="day-picker">
	<legend>Days of the week</legend>
	<div class="day-picker__bubbles" role="group" aria-label="Choose days of the week">
		{#each days as day (day.value)}
			<label
				class="day-option"
				style={`--day-tint: var(--hl-${day.pastel}-mid); --day-strong: var(--hl-${day.pastel}-strong); --day-soft: var(--hl-${day.pastel}-soft); --day-border: var(--hl-${day.pastel}-border)`}
			>
				<input
					type="checkbox"
					name={name}
					value={day.value}
					aria-label={day.label}
					checked={value.includes(day.value)}
					onchange={(event) => updateDay(day.value, event.currentTarget.checked)}
				/>
				<span class="day-bubble" aria-hidden="true">
					{#if value.includes(day.value)}
						<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5">
							<path d="m5 12 4 4L19 6" />
						</svg>
					{:else}
						{day.short}
					{/if}
				</span>
			</label>
		{/each}
	</div>
	<div class="day-picker__presets" role="group" aria-label="Day presets">
		{#each DAY_PRESETS as preset (preset.id)}
			<button
				class="btn btn-secondary btn-sm"
				class:active={matchesDayPreset(value, preset.id)}
				type="button"
				aria-pressed={matchesDayPreset(value, preset.id)}
				onclick={() => (value = daysForPreset(preset.id))}
			>
				{preset.label}
			</button>
		{/each}
	</div>
</fieldset>

<style>
	.day-picker {
		min-width: 0;
		margin: 0;
		padding: 0;
		border: 0;
	}

	legend {
		margin-bottom: var(--hl-space-2);
		font-weight: 650;
	}

	.day-picker__bubbles,
	.day-picker__presets {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		justify-content: flex-start;
		gap: 10px;
	}

	.day-picker__presets {
		margin-top: 10px;
	}

	.day-option {
		position: relative;
		display: inline-grid;
		width: 44px;
		height: 44px;
		place-items: center;
		cursor: pointer;
	}

	.day-option input {
		position: absolute;
		width: 1px;
		height: 1px;
		overflow: hidden;
		opacity: 0;
	}

	.day-bubble {
		display: grid;
		width: 44px;
		height: 44px;
		place-items: center;
		border: 2px solid var(--day-border);
		border-radius: 50%;
		background: var(--day-soft);
		color: var(--day-strong);
		font-weight: 700;
		transition:
			background-color 160ms ease,
			border-color 160ms ease,
			color 160ms ease,
			transform 220ms cubic-bezier(0.2, 1.7, 0.4, 1);
	}

	.day-bubble svg {
		width: 20px;
		height: 20px;
	}

	.day-option input:checked + .day-bubble {
		transform: scale(1.05);
		border-color: var(--day-strong);
		background: var(--day-tint);
		color: var(--hl-text);
		box-shadow: 0 5px 12px color-mix(in srgb, var(--day-strong) 32%, transparent);
		animation: day-pop 260ms cubic-bezier(0.2, 1.7, 0.4, 1);
	}

	.day-picker__presets .active {
		border-color: transparent;
		background: var(--hl-primary-gradient);
		color: var(--hl-text);
		font-weight: 750;
	}

	.day-option input:focus-visible + .day-bubble {
		outline: 3px solid color-mix(in srgb, var(--day-strong) 28%, transparent);
		outline-offset: 3px;
	}

	@keyframes day-pop {
		0% {
			transform: scale(0.78);
		}
		70% {
			transform: scale(1.14);
		}
		100% {
			transform: scale(1.05);
		}
	}

	@media (prefers-reduced-motion: reduce) {
		.day-bubble,
		.day-option input:checked + .day-bubble {
			animation: none;
			transition: none;
		}
	}

	@media (max-width: 400px) {
		.day-option,
		.day-bubble {
			width: 38px;
			height: 38px;
		}
	}
</style>
