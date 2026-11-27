<script lang="ts">
	import { tick } from 'svelte';
	import { popover } from '$lib/popover';

	export interface SelectOption {
		value: string;
		label: string;
	}

	interface Props {
		id: string;
		name: string;
		label: string;
		options: readonly SelectOption[];
		value?: string;
		placeholder?: string;
		required?: boolean;
	}

	let {
		id,
		name,
		label,
		options,
		value = $bindable(''),
		placeholder = 'Choose an option',
		required = false
	}: Props = $props();
	let isOpen = $state(false);
	let query = $state('');
	let activeIndex = $state(0);
	let trigger = $state<HTMLButtonElement>();
	let search = $state<HTMLInputElement>();
	let optionButtons = $state<HTMLButtonElement[]>([]);
	let typeaheadTimer: ReturnType<typeof setTimeout> | undefined;

	const searchable = $derived(options.length > 8);
	const filteredOptions = $derived(
		options.filter((option) => option.label.toLocaleLowerCase().includes(query.trim().toLocaleLowerCase()))
	);
	const selectedLabel = $derived(options.find((option) => option.value === value)?.label ?? '');

	function close() {
		isOpen = false;
		query = '';
	}

	async function open() {
		isOpen = true;
		activeIndex = Math.max(0, filteredOptions.findIndex((option) => option.value === value));
		await tick();
		if (searchable) search?.focus();
		else optionButtons[activeIndex]?.focus();
	}

	function choose(option: SelectOption) {
		value = option.value;
		close();
		trigger?.focus();
	}

	function onTriggerKeydown(event: KeyboardEvent) {
		if (event.key === 'ArrowDown' || event.key === 'Enter' || event.key === ' ') {
			event.preventDefault();
			if (!isOpen) void open();
		}
	}

	function onListKeydown(event: KeyboardEvent) {
		if (!filteredOptions.length) return;
		if (event.key === 'ArrowDown') {
			event.preventDefault();
			activeIndex = (activeIndex + 1) % filteredOptions.length;
			optionButtons[activeIndex]?.focus();
		} else if (event.key === 'ArrowUp') {
			event.preventDefault();
			activeIndex = (activeIndex - 1 + filteredOptions.length) % filteredOptions.length;
			optionButtons[activeIndex]?.focus();
		} else if (event.key === 'Enter') {
			event.preventDefault();
			const option = filteredOptions[activeIndex];
			if (option) choose(option);
		} else if (event.key.length === 1 && !searchable) {
			query += event.key;
			activeIndex = Math.max(0, filteredOptions.findIndex((option) =>
				option.label.toLocaleLowerCase().startsWith(query.toLocaleLowerCase())
			));
			if (typeaheadTimer) clearTimeout(typeaheadTimer);
			typeaheadTimer = setTimeout(() => (query = ''), 700);
			void tick().then(() => optionButtons[activeIndex]?.focus());
		}
	}
</script>

<input type="hidden" {name} {value} required={required} />
<div class="select-root" use:popover={{ open: isOpen, onClose: close, trigger }}>
	<button
		bind:this={trigger}
		id={id}
		class="select-trigger"
		type="button"
		aria-label={label}
		aria-haspopup="listbox"
		aria-expanded={isOpen}
		aria-controls={`${id}-options`}
		onclick={() => (isOpen ? close() : void open())}
		onkeydown={onTriggerKeydown}
	>
		<span class:placeholder={!selectedLabel}>{selectedLabel || placeholder}</span>
		<span class="select-chevron" aria-hidden="true"></span>
	</button>
	{#if isOpen}
		<div class="select-popover">
			{#if searchable}
				<label class="sr-only" for={`${id}-search`}>{label} search</label>
				<input bind:this={search} id={`${id}-search`} class="select-search" type="search" bind:value={query} placeholder="Search options" oninput={() => (activeIndex = 0)} onkeydown={onListKeydown} />
			{/if}
			<div id={`${id}-options`} class="select-options" role="listbox" aria-label={label} tabindex="-1" onkeydown={onListKeydown}>
				{#each filteredOptions as option, index (option.value)}
					<button
						bind:this={optionButtons[index]}
						class="select-option"
						class:active={index === activeIndex}
						type="button"
						role="option"
						aria-selected={value === option.value}
						onmouseenter={() => (activeIndex = index)}
						onclick={() => choose(option)}
					>{option.label}</button>
				{:else}
					<p class="select-empty">No options match that search.</p>
				{/each}
			</div>
		</div>
	{/if}
</div>

<style>
	.select-root { position: relative; }
	.select-trigger { display: flex; width: 100%; min-height: 48px; align-items: center; justify-content: space-between; gap: 0.75rem; padding: 0.5rem 0.75rem; border: 2px solid var(--hl-control-border); border-radius: var(--hl-radius-control); background: var(--hl-control-tint); color: var(--hl-text); text-align: left; cursor: pointer; }
	.select-trigger:hover { border-color: var(--hl-control-strong); }
	.placeholder { color: var(--hl-muted); }
	.select-chevron { width: 0.55rem; height: 0.55rem; flex: 0 0 auto; transform: translateY(-2px) rotate(45deg); border-right: 2px solid var(--hl-control-strong); border-bottom: 2px solid var(--hl-control-strong); }
	.select-popover { position: absolute; z-index: 1000; top: calc(100% + 0.35rem); right: 0; left: 0; display: grid; gap: 0.4rem; padding: 0.45rem; border: 2px solid var(--hl-control-border); border-radius: var(--hl-radius-control); background: var(--hl-control-tint); box-shadow: var(--hl-shadow); }
	.select-search { min-height: 42px !important; }
	.select-options { max-height: 16rem; overflow: auto; }
	.select-option { display: block; width: 100%; min-height: 42px; padding: 0.55rem 0.7rem; border: 0; border-radius: 10px; background: transparent; color: var(--hl-text); text-align: left; cursor: pointer; }
	.select-option:hover, .select-option.active, .select-option[aria-selected='true'] { background: var(--hl-primary-soft); color: var(--hl-primary-strong); }
	.select-empty { margin: 0; padding: 0.7rem; color: var(--hl-muted); }
</style>
