<script lang="ts">
	import { popover } from '$lib/popover';

	interface Props {
		id: string;
		name: string;
		label: string;
		value?: string;
		min?: string;
	}

	let { id, name, label, value = $bindable(''), min = '' }: Props = $props();
	let isOpen = $state(false);
	let trigger = $state<HTMLButtonElement>();
	const today = localDate(new Date());
	let shownMonth = $state(value ? new Date(`${value}T12:00:00`) : new Date());

	const days = $derived.by(() => {
		const first = new Date(shownMonth.getFullYear(), shownMonth.getMonth(), 1);
		const startOffset = (first.getDay() + 6) % 7;
		return Array.from({ length: 42 }, (_, index) => {
			const date = new Date(first.getFullYear(), first.getMonth(), index - startOffset + 1);
			return { date: localDate(date), day: date.getDate(), inMonth: date.getMonth() === shownMonth.getMonth() };
		});
	});
	const monthLabel = $derived(
		new Intl.DateTimeFormat('en', { month: 'long', year: 'numeric' }).format(shownMonth)
	);
	const selectedLabel = $derived(
		value
			? new Intl.DateTimeFormat('en', { weekday: 'short', day: 'numeric', month: 'short' }).format(new Date(`${value}T12:00:00`))
			: ''
	);

	function localDate(date: Date): string {
		const year = date.getFullYear();
		const month = String(date.getMonth() + 1).padStart(2, '0');
		const day = String(date.getDate()).padStart(2, '0');
		return `${year}-${month}-${day}`;
	}

	function moveMonth(amount: number) {
		shownMonth = new Date(shownMonth.getFullYear(), shownMonth.getMonth() + amount, 1);
	}

	function choose(date: string) {
		value = date;
		isOpen = false;
		trigger?.focus();
	}

	$effect(() => {
		if (min && value && value < min) value = min;
	});
</script>

<input type="hidden" {name} {value} required />
<div class="date-root" use:popover={{ open: isOpen, onClose: () => (isOpen = false), trigger }}>
	<button
		bind:this={trigger}
		id={id}
		class="date-trigger"
		type="button"
		aria-label={label}
		aria-haspopup="dialog"
		aria-expanded={isOpen}
		onclick={() => (isOpen = true)}
	>{selectedLabel || 'Choose date'}<span aria-hidden="true">▾</span></button>
	{#if isOpen}
		<div class="date-popover" role="dialog" aria-label={label}>
			<div class="calendar-heading">
				<button class="calendar-nav" type="button" aria-label="Previous month" onclick={() => moveMonth(-1)}>‹</button>
				<strong aria-live="polite">{monthLabel}</strong>
				<button class="calendar-nav" type="button" aria-label="Next month" onclick={() => moveMonth(1)}>›</button>
			</div>
			<div class="calendar-grid calendar-weekdays" aria-hidden="true">
				{#each ['M', 'T', 'W', 'T', 'F', 'S', 'S'] as weekday, index (`${weekday}-${index}`)}<span>{weekday}</span>{/each}
			</div>
			<div class="calendar-grid">
				{#each days as day (day.date)}
					<button
						class="calendar-day"
						class:other-month={!day.inMonth}
						class:today={day.date === today}
						class:selected={day.date === value}
						type="button"
						aria-label={new Intl.DateTimeFormat('en', { weekday: 'long', day: 'numeric', month: 'long' }).format(new Date(`${day.date}T12:00:00`))}
						aria-current={day.date === today ? 'date' : undefined}
						disabled={Boolean(min && day.date < min)}
						onclick={() => choose(day.date)}
					>{day.day}</button>
				{/each}
			</div>
			<button class="today-button" type="button" disabled={Boolean(min && today < min)} onclick={() => choose(today)}>Today</button>
		</div>
	{/if}
</div>

<style>
	.date-root { position: relative; }
	.date-trigger { display: flex; width: 100%; min-height: 48px; align-items: center; justify-content: space-between; gap: 0.75rem; padding: 0.5rem 0.75rem; border: 2px solid var(--hl-control-border); border-radius: var(--hl-radius-control); background: var(--hl-control-tint); color: var(--hl-text); text-align: left; cursor: pointer; }
	.date-trigger:hover { border-color: var(--hl-control-strong); }
	.date-popover { position: absolute; z-index: 1000; top: calc(100% + 0.35rem); left: 0; width: min(20rem, calc(100vw - 2rem)); padding: 0.75rem; border: 2px solid var(--hl-control-border); border-radius: var(--hl-radius-control); background: var(--hl-control-tint); box-shadow: var(--hl-shadow); }
	.calendar-heading { display: flex; align-items: center; justify-content: space-between; margin-bottom: 0.5rem; }
	.calendar-nav, .today-button { min-width: 40px; min-height: 40px; border: 0; border-radius: 999px; background: var(--hl-primary-soft); color: var(--hl-primary-strong); font-size: 1.4rem; cursor: pointer; }
	.calendar-grid { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: 2px; }
	.calendar-weekdays { margin-bottom: 0.25rem; color: var(--hl-muted); font-size: 0.78rem; font-weight: 700; text-align: center; }
	.calendar-day { min-width: 0; aspect-ratio: 1; border: 0; border-radius: 50%; background: transparent; color: var(--hl-text); cursor: pointer; }
	.calendar-day:hover, .calendar-day.today { background: var(--hl-lemon); color: var(--hl-lemon-strong); }
	.calendar-day.selected { background: var(--hl-primary-gradient); color: var(--hl-text); font-weight: 800; }
	.calendar-day.other-month { color: var(--hl-muted); opacity: 0.55; }
	.calendar-day:disabled, .today-button:disabled { cursor: not-allowed; opacity: 0.35; }
	.today-button { width: 100%; min-height: 36px; margin-top: 0.5rem; font-size: 0.85rem; font-weight: 700; }
</style>
