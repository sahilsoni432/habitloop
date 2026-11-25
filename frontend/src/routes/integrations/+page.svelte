<script lang="ts">
	import { enhance } from '$app/forms';
	import type { SubmitFunction } from '@sveltejs/kit';
	import type { PageProps } from './$types';
	import { INTEGRATION_PROVIDERS } from '$lib/community';
	import { dashboardState } from '$lib/state/dashboard.svelte';

	let { data, form }: PageProps = $props();
	let selectedProvider = $state<(typeof INTEGRATION_PROVIDERS)[number]>('DEMO_WEARABLE');
	let oneTimeIngestKey = $state<string | null>(null);

	const enhanceIntegrations: SubmitFunction = () => async ({ result, update }) => {
		await update();
		if (result.type !== 'success' || !result.data) return;
		if (typeof result.data.message === 'string') dashboardState.flash(result.data.message);
		if (typeof result.data.ingestKey === 'string') oneTimeIngestKey = result.data.ingestKey;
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
		if (provider) selectedProvider = provider;
	}
</script>

<svelte:head>
	<title>Integrations | HabitLoop</title>
</svelte:head>

<h1>Integrations</h1>
<p>Connect supported partners and wearable devices.</p>

{#if dashboardState.flashMessages.length > 0}
	<p class="notice" role="status" aria-live="polite">{dashboardState.flashMessages[0]}</p>
{/if}
{#if form?.error}
	<p class="error" role="alert">{form.error}</p>
{/if}
{#if oneTimeIngestKey}
	<p class="key-notice" role="status">
		Connection created. Copy this ingest key now; it will not be available again:
		<code>{oneTimeIngestKey}</code>
	</p>
{/if}

<section aria-labelledby="providers-heading">
	<h2 id="providers-heading">Providers</h2>
	<div class="provider-grid">
		{#each INTEGRATION_PROVIDERS as provider (provider)}
			<hl-partner-tile
				partner-id={provider}
				name={providerName(provider)}
				connected={hasActiveConnection(provider)}
				action-label={hasActiveConnection(provider) ? 'Select provider' : 'Choose provider'}
				onpartner-connect={chooseProvider}
			></hl-partner-tile>
		{/each}
	</div>
</section>

<section class="panel" aria-labelledby="link-heading">
	<h2 id="link-heading">Link an integration</h2>
	<form method="POST" action="?/link" use:enhance={enhanceIntegrations}>
		<label for="integration-provider">Provider</label>
		<select id="integration-provider" name="provider" bind:value={selectedProvider} required>
			{#each INTEGRATION_PROVIDERS as provider (provider)}
				<option value={provider}>{providerName(provider)}</option>
			{/each}
		</select>
		<label for="integration-activity">Activity</label>
		<select id="integration-activity" name="activityId" required>
			<option value="">Choose an activity</option>
			{#each data.activities as activity (activity.id)}
				<option value={activity.id}>{activity.name}</option>
			{/each}
		</select>
		<button type="submit" disabled={data.activities.length === 0}>Link integration</button>
	</form>
	{#if data.activities.length === 0}
		<p>Create an active activity before linking an integration.</p>
	{/if}
</section>

<section aria-labelledby="connections-heading">
	<h2 id="connections-heading">Connections</h2>
	{#if data.connections.length === 0}
		<p>No integrations have been linked.</p>
	{:else}
		<ul class="connections">
			{#each data.connections as connection (connection.id)}
				<li>
					<div>
						<strong>{providerName(connection.provider)}</strong>
						<span>{activityName(connection.activityId)}</span>
						{#if connection.revokedAt}
							<span class="revoked">Revoked</span>
						{:else}
							<span>Connected</span>
						{/if}
					</div>
					{#if !connection.revokedAt}
						<div class="actions">
							<form method="POST" action="?/demoEvent" use:enhance={enhanceIntegrations}>
								<input type="hidden" name="connectionId" value={connection.id} />
								<button type="submit">Send demo device event</button>
							</form>
							<form method="POST" action="?/revoke" use:enhance={enhanceIntegrations}>
								<input type="hidden" name="connectionId" value={connection.id} />
								<button type="submit" class="secondary">Revoke</button>
							</form>
						</div>
					{/if}
				</li>
			{/each}
		</ul>
	{/if}
</section>

<style>
	.provider-grid {
		display: grid;
		grid-template-columns: repeat(auto-fit, minmax(14rem, 1fr));
		gap: 1rem;
	}

	.panel,
	.connections li {
		border: 1px solid #d5deeb;
		border-radius: 0.75rem;
		background: white;
		padding: 1rem;
		margin: 1rem 0;
	}

	form {
		display: grid;
		grid-template-columns: repeat(auto-fit, minmax(12rem, 1fr));
		gap: 0.65rem;
		align-items: center;
	}

	select {
		border: 1px solid #aebbd0;
		border-radius: 0.35rem;
		padding: 0.55rem;
		font: inherit;
	}

	button {
		border: 1px solid #3c72bd;
		border-radius: 0.4rem;
		background: #3c72bd;
		color: white;
		cursor: pointer;
		padding: 0.5rem 0.75rem;
		font: inherit;
	}

	button:disabled {
		cursor: not-allowed;
		opacity: 0.6;
	}

	button.secondary {
		background: white;
		color: #203047;
	}

	.connections {
		display: grid;
		gap: 0.5rem;
		padding: 0;
		list-style: none;
	}

	.connections li,
	.connections li > div:first-child {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 0.75rem;
	}

	.connections li > div:first-child {
		flex: 1 1 16rem;
	}

	.revoked {
		color: #6a7585;
	}

	.actions {
		display: flex;
		flex-wrap: wrap;
		gap: 0.5rem;
	}

	.actions form {
		display: inline-flex;
	}

	.notice,
	.key-notice,
	.error {
		border-radius: 0.4rem;
		padding: 0.75rem;
		overflow-wrap: anywhere;
	}

	.notice {
		background: #eaf1fb;
	}

	.key-notice {
		background: #fff4d6;
	}

	.error {
		background: #fff0ee;
		color: #8c241a;
	}
</style>
