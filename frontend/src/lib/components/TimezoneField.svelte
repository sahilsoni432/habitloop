<script lang="ts">
	import { onMount } from 'svelte';
	import { timezoneOptions } from '$lib/timezones';
	import { popover } from '$lib/popover';

	interface Props {
		name: string;
		value?: string;
		autoDetect?: boolean;
	}

	let { name, value = $bindable('UTC'), autoDetect = false }: Props = $props();
	let isOpen = $state(false);
	let query = $state('');
	let trigger = $state<HTMLButtonElement>();

	const timezones = $derived.by(() => {
		const supported =
			typeof Intl.supportedValuesOf === 'function'
				? Intl.supportedValuesOf('timeZone')
				: timezoneOptions();
		return [...new Set(['UTC', ...timezoneOptions(value), ...supported, value])].sort(
			(left, right) => left.localeCompare(right)
		);
	});

	const filteredTimezones = $derived(
		timezones.filter((timezone) => {
			const label = timezoneLabel(timezone);
			const searchText = `${timezone} ${label}`.toLocaleLowerCase();
			return searchText.includes(query.trim().toLocaleLowerCase());
		})
	);

	function offsetFor(timezone: string): string {
		const name = new Intl.DateTimeFormat('en', {
			timeZone: timezone,
			timeZoneName: 'longOffset'
		})
			.formatToParts(new Date())
			.find((part) => part.type === 'timeZoneName')?.value;
		if (!name || name === 'GMT') return 'GMT+0:00';
		return name.replace(/^GMT([+-])0(\d)/, 'GMT$1$2');
	}

	function timezoneLabel(timezone: string): string {
		if (timezone === 'UTC') return 'UTC — Coordinated Universal Time';

		const parts = timezone.split('/');
		const cities: Record<string, string> = {
			'Asia/Calcutta': 'Kolkata',
			'Asia/Kolkata': 'Kolkata'
		};
		const countries: Record<string, string> = {
			'America/Chicago': 'United States',
			'America/Denver': 'United States',
			'America/Los_Angeles': 'United States',
			'America/New_York': 'United States',
			'America/Toronto': 'Canada',
			'Asia/Calcutta': 'India',
			'Asia/Kolkata': 'India',
			'Asia/Singapore': 'Singapore',
			'Asia/Tokyo': 'Japan',
			'Australia/Sydney': 'Australia',
			'Europe/Berlin': 'Germany',
			'Europe/London': 'United Kingdom',
			'Europe/Paris': 'France'
		};
		const city = cities[timezone] ?? (parts.at(-1) ?? timezone).replaceAll('_', ' ');
		const place = countries[timezone] ?? (parts.length > 1 ? parts[0].replaceAll('_', ' ') : 'Other');
		return `${city} — ${place} (${offsetFor(timezone)})`;
	}

	function friendlyTimezone(timezone: string): string {
		const labels: Record<string, string> = {
			'America/Chicago': 'United States · Chicago',
			'America/Denver': 'United States · Denver',
			'America/Los_Angeles': 'United States · Los Angeles',
			'America/New_York': 'United States · New York',
			'America/Toronto': 'Canada · Toronto',
			'Asia/Calcutta': 'India · Kolkata',
			'Asia/Kolkata': 'India · Kolkata',
			'Asia/Singapore': 'Singapore · Singapore',
			'Asia/Tokyo': 'Japan · Tokyo',
			'Australia/Sydney': 'Australia · Sydney',
			'Europe/Berlin': 'Germany · Berlin',
			'Europe/London': 'United Kingdom · London',
			'Europe/Paris': 'France · Paris'
		};
		return labels[timezone] ?? timezoneLabel(timezone).split(' (')[0].replace(' — ', ' · ');
	}

	function closePicker() {
		isOpen = false;
	}

	onMount(() => {
		if (autoDetect && (!value || value === 'UTC')) {
			value = Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC';
		}
	});
</script>

<input type="hidden" {name} {value} />
<div class="timezone-field" use:popover={{ open: isOpen, onClose: closePicker, trigger }}>
	<button
		bind:this={trigger}
		class="timezone-trigger"
		type="button"
		aria-expanded={isOpen}
		aria-label={`Timezone: ${friendlyTimezone(value)} (${offsetFor(value)}) · Change`}
		onclick={() => {
			isOpen = !isOpen;
			query = '';
		}}
	>
		<span aria-hidden="true">🌍</span>
		<span>{friendlyTimezone(value)} ({offsetFor(value)}) · Change</span>
	</button>
	{#if isOpen}
		<div class="timezone-picker">
			<label class="sr-only" for={`${name}-search`}>Search city or timezone</label>
			<input
				id={`${name}-search`}
				type="search"
				placeholder="Search city or timezone"
				autocomplete="off"
				bind:value={query}
			/>
			<div class="timezone-options" role="listbox" aria-label="Timezone options">
				{#each filteredTimezones as timezone (timezone)}
					<button
						class="timezone-option"
						type="button"
						role="option"
						aria-selected={value === timezone}
						aria-label={`${timezoneLabel(timezone)}, ${timezone}`}
						onclick={() => {
							value = timezone;
							closePicker();
							trigger?.focus();
						}}
					>
						<span>{timezoneLabel(timezone)}</span>
						<small>{timezone}</small>
					</button>
				{:else}
					<p class="timezone-empty">No timezones match that search.</p>
				{/each}
			</div>
		</div>
	{/if}
</div>

<style>
	.timezone-field {
		position: relative;
	}

	.timezone-trigger {
		display: inline-flex;
		min-height: 36px;
		align-items: center;
		gap: var(--hl-space-1);
		padding: 0;
		border: 0;
		background: transparent;
		color: var(--hl-muted);
		font-size: var(--hl-font-size-sm);
		text-align: left;
		cursor: pointer;
	}

	.timezone-trigger:hover {
		color: var(--hl-primary-strong);
	}

	.timezone-picker {
		position: absolute;
		z-index: 1000;
		top: calc(100% + var(--hl-space-2));
		right: 0;
		left: 0;
		display: grid;
		gap: var(--hl-space-2);
		padding: var(--hl-space-2);
		border: 2px solid var(--hl-peach-border);
		border-radius: var(--hl-radius-control);
		background: var(--hl-peach-soft);
		box-shadow: var(--hl-shadow);
	}

	.timezone-options {
		max-height: 15rem;
		overflow-y: auto;
	}

	.timezone-option {
		display: grid;
		width: 100%;
		gap: 2px;
		padding: var(--hl-space-2);
		border: 0;
		border-radius: 10px;
		background: transparent;
		color: var(--hl-text);
		text-align: left;
		cursor: pointer;
	}

	.timezone-option:hover,
	.timezone-option[aria-selected='true'] {
		background: var(--hl-peach);
	}

	.timezone-option small,
	.timezone-empty {
		color: var(--hl-muted);
		font-size: var(--hl-font-size-sm);
	}

	.timezone-empty {
		margin: var(--hl-space-2);
	}
</style>
