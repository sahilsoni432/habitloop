<script lang="ts">
	import { popover } from '$lib/popover';

	interface Props {
		id: string;
		name: string;
		label: string;
		value?: string;
	}

	let { id, name, label, value = $bindable('09:00') }: Props = $props();
	let isOpen = $state(false);
	let trigger = $state<HTMLButtonElement>();
	const hourPart = $derived(value.split(':')[0] ?? '09');
	const minutePart = $derived(value.split(':')[1] ?? '00');
	const hour = $derived(Number(hourPart));
	const minute = $derived(Number(minutePart));
	const quickTimes = [
		{ label: '🌅 Morning', time: '07:00' },
		{ label: '☀️ Midday', time: '12:00' },
		{ label: '🌇 Evening', time: '18:00' },
		{ label: '🌙 Night', time: '21:00' }
	];
	const minutes = ['00', '15', '30', '45'];

	function chooseHour(nextHour: number) {
		value = `${String(nextHour).padStart(2, '0')}:${minutePart}`;
	}

	function chooseMinute(nextMinute: string) {
		value = `${hourPart}:${nextMinute}`;
		isOpen = false;
		trigger?.focus();
	}

	function chooseTime(time: string) {
		value = time;
		isOpen = false;
		trigger?.focus();
	}
</script>

<input type="hidden" {name} {value} required />
<div class="time-root" use:popover={{ open: isOpen, onClose: () => (isOpen = false), trigger }}>
	<button
		bind:this={trigger}
		id={id}
		class="time-trigger"
		type="button"
		aria-label={label}
		aria-haspopup="dialog"
		aria-expanded={isOpen}
		onclick={() => (isOpen = !isOpen)}
	>{value}<span aria-hidden="true">▾</span></button>
	{#if isOpen}
		<div class="time-popover" role="dialog" aria-label={label}>
			<div class="quick-times" aria-label="Quick times">
				{#each quickTimes as quick (quick.time)}
					<button class="time-chip" type="button" onclick={() => chooseTime(quick.time)}>{quick.label} <strong>{quick.time}</strong></button>
				{/each}
			</div>
			<p class="time-label">Hour</p>
			<div class="hour-grid" aria-label="24-hour selection">
				{#each Array.from({ length: 24 }, (_, index) => index) as item (item)}
					<button class="time-choice" class:selected={item === hour} type="button" aria-pressed={item === hour} onclick={() => chooseHour(item)}>{String(item).padStart(2, '0')}</button>
				{/each}
			</div>
			<p class="time-label">Minute</p>
			<div class="minute-grid" aria-label="Minute selection">
				{#each minutes as item (item)}
					<button class="time-choice" class:selected={item === minutePart} type="button" aria-pressed={item === minutePart} onclick={() => chooseMinute(item)}>{item}</button>
				{/each}
			</div>
		</div>
	{/if}
</div>

<style>
	.time-root { position: relative; }
	.time-trigger { display: flex; width: 100%; min-height: 48px; align-items: center; justify-content: space-between; padding: 0.5rem 0.75rem; border: 2px solid var(--hl-control-border); border-radius: var(--hl-radius-control); background: var(--hl-control-tint); color: var(--hl-text); text-align: left; cursor: pointer; }
	.time-trigger:hover { border-color: var(--hl-control-strong); }
	.time-popover { position: absolute; z-index: 1000; top: calc(100% + 0.35rem); left: 0; width: min(23rem, calc(100vw - 2rem)); max-height: min(75vh, 34rem); overflow-y: auto; padding: 0.75rem; border: 2px solid var(--hl-control-border); border-radius: var(--hl-radius-control); background: var(--hl-control-tint); box-shadow: var(--hl-shadow); }
	.quick-times { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0.4rem; }
	.time-chip { display: grid; min-height: 48px; justify-items: start; padding: 0.4rem 0.55rem; border: 1px solid var(--hl-control-border); border-radius: 12px; background: var(--hl-surface); color: var(--hl-text); text-align: left; cursor: pointer; }
	.time-chip strong { color: var(--hl-primary-strong); font-size: 0.8rem; }
	.time-label { margin: 0.75rem 0 0.3rem; color: var(--hl-muted); font-size: 0.8rem; font-weight: 700; }
	.hour-grid { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 0.25rem; }
	.minute-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 0.3rem; }
	.time-choice { min-height: 38px; border: 1px solid var(--hl-control-border); border-radius: 10px; background: var(--hl-surface); color: var(--hl-text); cursor: pointer; }
	.time-choice:hover, .time-choice.selected { border-color: var(--hl-primary); background: var(--hl-primary-soft); color: var(--hl-primary-strong); font-weight: 750; }
</style>
