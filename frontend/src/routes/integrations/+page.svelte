<script lang="ts">
	import { tick } from 'svelte';
	import { enhance } from '$app/forms';
	import type { SubmitFunction } from '@sveltejs/kit';
	import type { PageProps } from './$types';
	import { INTEGRATION_PROVIDERS } from '$lib/community';
	import { flashState } from '$lib/state/flash.svelte';
	import { pastelFor } from '$lib/pastel';
	import ConfirmButton from '$lib/components/ConfirmButton.svelte';
	import CopyButton from '$lib/components/CopyButton.svelte';
	import Select from '$lib/components/Select.svelte';
	import { markSubmitPending } from '$lib/form-pending';

	let { data }: PageProps = $props();
	let selectedProvider = $state<(typeof INTEGRATION_PROVIDERS)[number]>('DEMO_WEARABLE');
	let oneTimeIngestKey = $state<string | null>(null);
	let inlineErrors = $state<Record<string, string>>({});
	const providerOptions = INTEGRATION_PROVIDERS.map((provider) => ({
		value: provider,
		label: provider.replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase())
	}));
	const activityOptions = $derived(data.activities.map((activity) => ({ value: activity.id, label: activity.name })));
	const activeConnections = $derived(data.connections.filter((connection) => !connection.revokedAt));
	const revokedConnections = $derived(data.connections.filter((connection) => Boolean(connection.revokedAt)));

	const enhanceIntegrations: SubmitFunction = ({ formElement, submitter }) => {
		const restorePending = markSubmitPending(formElement, submitter);
		return async ({ result, update }) => {
			try {
				restorePending();
				await update();
				formElement.dispatchEvent(new Event('habitloop:action-complete'));
				const formId = formElement.dataset.formId ?? '';
				if (result.type === 'failure' && typeof result.data?.error === 'string') {
					inlineErrors[formId] = result.data.error;
					flashState.show(result.data.error, 'error');
					return;
				}
				if (result.type !== 'success' || !result.data) return;
				delete inlineErrors[formId];
				if (typeof result.data.message === 'string') flashState.show(result.data.message, 'success');
				if (typeof result.data.ingestKey === 'string') oneTimeIngestKey = result.data.ingestKey;
			} finally {
				restorePending();
			}
		};
	};

	function providerName(provider: string): string {
		return provider.replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase());
	}

	function activityName(activityId: string): string {
		return data.activities.find((activity) => activity.id === activityId)?.name ?? 'Activity';
	}

	function hasActiveConnection(provider: string): boolean {
		return data.connections.some((connection) => connection.provider === provider && !connection.revokedAt);
	}

	function chooseProvider(event: CustomEvent<{ partnerId: string }>) {
		const provider = INTEGRATION_PROVIDERS.find((candidate) => candidate === event.detail.partnerId);
		if (!provider) return;
		selectedProvider = provider;
		void tick().then(() => {
			document.getElementById('link-heading')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
			document.getElementById('integration-activity')?.focus({ preventScroll: true });
		});
	}

	async function scrollToLink() {
		document.getElementById('link-heading')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
		await tick();
		document.getElementById('integration-provider')?.focus({ preventScroll: true });
	}
</script>

<svelte:head>
	<title>Integrations | HabitLoop</title>
</svelte:head>

<div class="page-header">
	<div>
		<h1>Your devices, <span class="gradient-word">connected</span></h1>
		<p>Bring your activity data together, one partner at a time.</p>
	</div>
	<button class="btn btn-primary" type="button" onclick={scrollToLink}>＋ Connect a partner</button>
</div>

{#if oneTimeIngestKey}
	<section class="secret-ticket card pastel-lemon" aria-labelledby="ingest-key-heading" role="status">
		<div class="ticket-icon" aria-hidden="true">🔑</div>
		<div class="secret-content">
			<h2 id="ingest-key-heading">Your one-time ingest key</h2>
			<p>Copy this key now. It’s shown only once and can’t be retrieved later.</p>
			<code>{oneTimeIngestKey}</code>
		</div>
		<CopyButton text={oneTimeIngestKey} label="Copy key" />
	</section>
{/if}

<section aria-labelledby="providers-heading" class="provider-section">
	<div class="section-heading">
		<div><h2 id="providers-heading">Find your partner</h2><p>Connect wearables and apps you already use.</p></div>
		<span class="badge badge-muted">{INTEGRATION_PROVIDERS.length} providers</span>
	</div>
	<div class="provider-grid">
		{#each INTEGRATION_PROVIDERS as provider (provider)}
			<div class={`card pastel-${pastelFor(provider)} provider-tile`} style={`--hl-item-accent: var(--hl-${pastelFor(provider)}-strong)`}>
				<hl-partner-tile
					partner-id={provider}
					name={providerName(provider)}
					connected={hasActiveConnection(provider) || undefined}
					action-label={hasActiveConnection(provider) ? 'Add another' : 'Connect'}
					onpartner-connect={chooseProvider}
				></hl-partner-tile>
			</div>
		{/each}
	</div>
</section>

<section id="link-heading" class="card pastel-peach panel" aria-labelledby="link-title">
	<div class="link-intro">
		<span class="link-bubble" aria-hidden="true">↗</span>
		<div><h2 id="link-title">Link an integration</h2><p>Choose the habit to pair with this provider.</p></div>
	</div>
	<form class="form-grid" method="POST" action="?/link" data-form-id="link" use:enhance={enhanceIntegrations}>
		<div class="field">
			<label for="integration-provider">Provider</label>
			<Select id="integration-provider" name="provider" label="Provider" options={providerOptions} bind:value={selectedProvider} required />
		</div>
		<div class="field">
			<label for="integration-activity">Activity</label>
			<Select id="integration-activity" name="activityId" label="Activity" options={activityOptions} required />
		</div>
		<button class="btn btn-primary" type="submit" disabled={data.activities.length === 0}>Link integration</button>
		{#if inlineErrors.link}<p class="field-error" role="alert">{inlineErrors.link}</p>{/if}
	</form>
	{#if data.activities.length === 0}<p class="hint">Create an active habit before linking an integration.</p>{/if}
</section>

<section aria-labelledby="connections-heading">
	<div class="section-heading">
		<div><h2 id="connections-heading">Your connections</h2><p>Manage the devices paired with your habits.</p></div>
		<span class="badge badge-muted">{activeConnections.length} active</span>
	</div>
	{#if activeConnections.length === 0}
		<div class="empty">
			<span class="empty-blob" aria-hidden="true">
				<svg viewBox="0 0 48 48" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round" focusable="false">
					<path d="M19 4h10l2 9H17l2-9ZM19 44h10l2-9H17l2 9Z" />
					<rect x="13" y="13" width="22" height="22" rx="7" />
					<path d="M24 18v7l5 3" />
				</svg>
			</span>
			<h3>No devices connected</h3>
			<p>Connect a partner to start syncing activity with your habits.</p>
			<button class="btn btn-primary" type="button" onclick={scrollToLink}>＋ Connect a device</button>
		</div>
	{:else}
		<ul class="connections">
			{#each activeConnections as connection (connection.id)}
				<li class={`card pastel-${pastelFor(connection.provider)} connection-card`} style={`--hl-item-accent: var(--hl-${pastelFor(connection.provider)}-strong)`}>
					<div class="connection-icon" aria-hidden="true">⌚</div>
					<div class="connection-meta">
						<strong>{providerName(connection.provider)}</strong>
						<span>{activityName(connection.activityId)}</span>
						<span class="activity-chip">Habit · {activityName(connection.activityId)}</span>
					</div>
					<span class="badge badge-success">Connected</span>
					<div class="actions">
						<form method="POST" action="?/demoEvent" data-form-id={`demo-${connection.id}`} use:enhance={enhanceIntegrations}>
							<input type="hidden" name="connectionId" value={connection.id} />
							<button class="btn btn-primary btn-sm" type="submit"><span aria-hidden="true">⚡</span> Send demo event</button>
							{#if inlineErrors[`demo-${connection.id}`]}<p class="field-error" role="alert">{inlineErrors[`demo-${connection.id}`]}</p>{/if}
						</form>
						<form method="POST" action="?/revoke" data-form-id={`revoke-${connection.id}`} use:enhance={enhanceIntegrations}>
							<input type="hidden" name="connectionId" value={connection.id} />
							<ConfirmButton label="Revoke" />
							{#if inlineErrors[`revoke-${connection.id}`]}<p class="field-error" role="alert">{inlineErrors[`revoke-${connection.id}`]}</p>{/if}
						</form>
					</div>
				</li>
			{/each}
		</ul>
	{/if}
	{#if revokedConnections.length > 0}
		<details class="revoked-section">
			<summary>Revoked ({revokedConnections.length})</summary>
			<p>Kept as a security record — the key no longer works.</p>
			<ul class="connections">
				{#each revokedConnections as connection (connection.id)}
					<li class={`card pastel-${pastelFor(connection.provider)} connection-card revoked-card`}>
						<div class="connection-icon" aria-hidden="true">⌚</div>
						<div class="connection-meta"><strong>{providerName(connection.provider)}</strong><span>Habit · {activityName(connection.activityId)}</span></div>
						<span class="badge badge-muted">Revoked</span>
					</li>
				{/each}
			</ul>
		</details>
	{/if}
</section>

<style>
	.page-header { align-items: center; }
	.page-header h1 { margin-bottom: 0.4rem; }
	.section-heading { display: flex; align-items: center; justify-content: space-between; gap: 1rem; margin-bottom: 0.85rem; }
	.section-heading h2, .section-heading p { margin: 0; }
	.section-heading p, .link-intro p { color: var(--hl-muted); font-size: 0.88rem; }
	.provider-section { margin-bottom: 1.5rem; }
	.provider-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 14rem), 1fr)); gap: 1rem; }
	.provider-tile { min-width: 0; }
	.provider-tile :global(hl-partner-tile) { display: block; }
	.panel { margin: 1rem 0 1.5rem; scroll-margin-top: 110px; }
	.link-intro { display: flex; align-items: center; gap: 0.75rem; margin-bottom: 0.85rem; }
	.link-intro h2, .link-intro p { margin: 0; }
	.link-bubble, .ticket-icon { display: grid; width: 2.7rem; height: 2.7rem; flex: 0 0 auto; place-items: center; border-radius: 50%; background: var(--hl-primary-gradient); color: var(--hl-text); font-size: 1.3rem; font-weight: 800; }
	.secret-ticket { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 0.9rem; margin-bottom: 1.5rem; }
	.ticket-icon { background: var(--hl-lemon-mid); }
	.secret-content h2, .secret-content p { margin: 0; }
	.secret-content p { color: var(--hl-muted); font-size: 0.88rem; }
	.secret-content code { display: inline-block; max-width: 100%; margin-top: 0.5rem; padding: 0.4rem 0.65rem; border: 1px dashed var(--hl-lemon-strong); border-radius: 10px; background: var(--hl-lemon-soft); color: var(--hl-text); font-size: 0.95rem; font-weight: 700; overflow-wrap: anywhere; }
	.connections { display: grid; gap: 0.65rem; padding: 0; list-style: none; }
	.connection-card { display: flex; align-items: center; flex-wrap: wrap; gap: 0.75rem; margin: 0; }
	.connection-icon { display: grid; width: 2.5rem; height: 2.5rem; flex: 0 0 auto; place-items: center; border-radius: 50%; background: var(--hl-peach-soft); font-size: 1.25rem; }
	.connection-meta { display: grid; flex: 1 1 12rem; min-width: 0; }
	.connection-meta > span { color: var(--hl-muted); font-size: 0.85rem; }
	.connection-meta .activity-chip { width: fit-content; margin-top: 0.25rem; padding: 0.1rem 0.55rem; border-radius: 999px; background: rgb(255 255 255 / 35%); font-size: 0.75rem; }
	.actions { display: flex; flex-wrap: wrap; gap: 0.4rem; }
	.actions form { display: grid; justify-items: start; gap: 0.2rem; }
	.secret-ticket + .provider-section { margin-top: 1rem; }
	.revoked-section { margin-top: 1rem; padding: 0.8rem 1rem; border: 2px solid var(--hl-sky-border); border-radius: var(--hl-radius-card); background: var(--hl-sky); }
	.revoked-section summary { cursor: pointer; font-weight: 750; }
	.revoked-section > p { margin: 0.5rem 0; color: var(--hl-muted); font-size: 0.85rem; }
	.revoked-card { box-shadow: none; }
	.empty { justify-items: center; text-align: center; }
	.empty-blob svg { width: 2.4rem; height: 2.4rem; }
	@media (max-width: 768px) { .connection-card .actions { width: 100%; } }
	@media (max-width: 640px) {
		.page-header { align-items: flex-start; }
		.page-header .btn { flex: 0 0 auto; min-height: 42px; padding-inline: 0.7rem; }
		.secret-ticket { grid-template-columns: auto minmax(0, 1fr); }
		.secret-ticket :global(button) { grid-column: 2; justify-self: start; }
	}
</style>
