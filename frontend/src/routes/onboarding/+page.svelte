<script lang="ts">
	import { page } from '$app/state';
	import { enhance } from '$app/forms';
	import type { SubmitFunction } from '@sveltejs/kit';
	import type { PageProps } from './$types';
	import SegmentedControl from '$lib/components/SegmentedControl.svelte';
	import type { SegmentOption } from '$lib/components/SegmentedControl.svelte';
	import TimezoneField from '$lib/components/TimezoneField.svelte';
	import { flashState } from '$lib/state/flash.svelte';

	let { form }: PageProps = $props();
	const authOptions: readonly SegmentOption[] = [
		{ value: 'login', label: 'Log in' },
		{ value: 'signup', label: 'Sign up' }
	];
	let authMode = $state(page.url.searchParams.get('mode') === 'signup' ? 'signup' : 'login');
	let tenantName = $state('');
	let tenantSlug = $state('');
	let slugManuallyEdited = $state(false);
	let signupTimezone = $state('UTC');
	let showPassword = $state(false);
	let inlineErrors = $state<Record<string, string>>({});

	function slugify(value: string): string {
		return value
			.toLocaleLowerCase()
			.replace(/[^a-z0-9]+/g, '-')
			.replace(/^-|-$/g, '');
	}

	const enhanceAuth: SubmitFunction = ({ submitter, formElement }) => {
		const submitButton = submitter instanceof HTMLButtonElement ? submitter : null;
		const formId = formElement.dataset.formId ?? '';
		if (submitButton) {
			submitButton.setAttribute('aria-busy', 'true');
			submitButton.disabled = true;
		}

		return async ({ result, update }) => {
			try {
				await update();
				if (result.type === 'failure' && typeof result.data?.error === 'string') {
					inlineErrors[formId] = result.data.error;
					flashState.show(result.data.error, 'error');
				} else if (result.type === 'success') {
					delete inlineErrors[formId];
				}
			} finally {
				submitButton?.removeAttribute('aria-busy');
				if (submitButton) submitButton.disabled = false;
			}
		};
	};
</script>

<svelte:head>
	<title>Welcome to HabitLoop</title>
</svelte:head>

<div class="onboarding">
	<section class="hero" aria-labelledby="hero-heading">
		<div class="hero-copy">
			<p class="eyebrow">Small steps. Big momentum.</p>
			<h1 id="hero-heading">Build habits that <span>actually stick</span></h1>
			<p class="hero-description">
				Make room for the routines that make you feel good — and keep showing up together.
			</p>
			<ul class="feature-chips" aria-label="HabitLoop features">
				<li class="chip-streak">🔥 Streaks</li>
				<li class="chip-challenges">🤝 Challenges with friends</li>
				<li class="chip-wearable">⌚ Wearable sync</li>
			</ul>
			<a class="guide-link" href="/about">New here? See how HabitLoop works</a>
		</div>

		<div class="hero-art" aria-hidden="true">
			<div class="art-blob blob-peach"></div>
			<div class="art-blob blob-pink"></div>
			<div class="art-blob blob-lemon"></div>
			<div class="mini-card streak-card">
				<span class="mini-label">CURRENT STREAK</span>
				<strong>7 days <span>🔥</span></strong>
				<div class="streak-dots"><i></i><i></i><i></i><i></i><i></i><i></i><i></i></div>
			</div>
			<div class="mini-card ring-card">
				<div class="progress-ring"><span>82%</span></div>
				<strong>On your way!</strong>
			</div>
			<div class="nice-sticker">Nice! <span>+1</span></div>
		</div>
	</section>

	<section class="auth-card card pastel-peach" aria-label="Account access">
		<div class="auth-mode">
			<SegmentedControl
				name="authMode"
				label="Choose an account option"
				options={authOptions}
				bind:value={authMode}
				required={false}
			/>
		</div>

		{#if authMode === 'login'}
			<form method="POST" action="?/login" data-form-id="login" use:enhance={enhanceAuth}>
				<div class="form-heading">
					<h2>Welcome back</h2>
					<p>Pick up where you left off.</p>
				</div>
				{#if inlineErrors.login || form?.error}
					<div class="alert alert-error auth-error" role="alert">
						<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
							<circle cx="12" cy="12" r="9" />
							<path d="M12 7v6m0 4h.01" />
						</svg>
						<span>{inlineErrors.login || form?.error}</span>
					</div>
				{/if}
				<div class="field">
					<label for="login-tenant">Workspace slug</label>
					<input
						id="login-tenant"
						name="tenantSlug"
						placeholder="e.g. sunrise-club"
						autocomplete="organization"
						required
						pattern="[a-z0-9\-]+"
					/>
				</div>
				<div class="field">
					<label for="login-email">Email</label>
					<input
						id="login-email"
						type="email"
						name="email"
						placeholder="you@example.com"
						autocomplete="email"
						required
					/>
				</div>
				<div class="field">
					<label for="login-password">Password</label>
					<input
						id="login-password"
						type="password"
						name="password"
						placeholder="Your password"
						autocomplete="current-password"
						required
					/>
				</div>
				<button class="btn btn-primary submit-button" type="submit">Log in</button>
				<p class="switch-prompt">New to HabitLoop? <button type="button" onclick={() => (authMode = 'signup')}>Sign up</button></p>
			</form>
		{:else}
			<form method="POST" action="?/signup" data-form-id="signup" use:enhance={enhanceAuth}>
				<div class="form-heading">
					<h2>Create your account</h2>
					<p>A fresh start is one small step away.</p>
				</div>
				{#if inlineErrors.signup || form?.error}
					<div class="alert alert-error auth-error" role="alert">
						<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
							<circle cx="12" cy="12" r="9" />
							<path d="M12 7v6m0 4h.01" />
						</svg>
						<span>{inlineErrors.signup || form?.error}</span>
					</div>
				{/if}
				<div class="field">
					<label for="signup-tenant-name">Workspace name</label>
					<input
						id="signup-tenant-name"
						name="tenantName"
						bind:value={tenantName}
						oninput={() => {
							if (!slugManuallyEdited) tenantSlug = slugify(tenantName);
						}}
						placeholder="e.g. Sunrise Club"
						autocomplete="organization"
						required
					/>
				</div>
				<div class="field">
					<label for="signup-tenant">Workspace slug</label>
					<input
						id="signup-tenant"
						name="tenantSlug"
						bind:value={tenantSlug}
						oninput={() => (slugManuallyEdited = true)}
						placeholder="e.g. sunrise-club"
						autocomplete="off"
						required
						pattern="[a-z0-9\-]+"
					/>
				</div>
				<div class="field">
					<label for="signup-name">Your name</label>
					<input
						id="signup-name"
						name="displayName"
						placeholder="e.g. Alex Morgan"
						autocomplete="name"
						required
					/>
				</div>
				<div class="field">
					<label for="signup-email">Email</label>
					<input
						id="signup-email"
						type="email"
						name="email"
						placeholder="you@example.com"
						autocomplete="email"
						required
					/>
				</div>
				<div class="field">
					<label for="signup-password">Password</label>
					<div class="password-control">
						<input
							id="signup-password"
							type={showPassword ? 'text' : 'password'}
							name="password"
							placeholder="Create a password"
							autocomplete="new-password"
							minlength="8"
							required
						/>
						<button
							class="password-toggle"
							type="button"
							aria-label={showPassword ? 'Hide password' : 'Show password'}
							aria-pressed={showPassword}
							onclick={() => (showPassword = !showPassword)}
						>{showPassword ? 'Hide' : 'Show'}</button>
					</div>
					<p class="hint">8+ characters</p>
				</div>
				<div class="field timezone-field-group">
					<span class="field-label">Timezone</span>
					<TimezoneField name="timezone" bind:value={signupTimezone} autoDetect />
				</div>
				<button class="btn btn-primary submit-button" type="submit">Create account</button>
				<p class="switch-prompt">Already have an account? <button type="button" onclick={() => (authMode = 'login')}>Log in</button></p>
			</form>
		{/if}
	</section>
</div>

<style>
	.onboarding {
		display: grid;
		min-height: min(760px, calc(100vh - 112px));
		grid-template-columns: minmax(0, 1.08fr) minmax(340px, 0.92fr);
		align-items: center;
		gap: clamp(2rem, 6vw, 5rem);
	}

	.hero {
		display: flex;
		min-height: 34rem;
		flex-direction: column;
		justify-content: center;
		gap: var(--hl-space-4);
	}

	.hero-copy {
		max-width: 35rem;
	}

	.eyebrow {
		margin: 0 0 var(--hl-space-3);
		color: var(--hl-primary-strong);
		font-size: var(--hl-font-size-sm);
		font-weight: 750;
		letter-spacing: 0.09em;
		text-transform: uppercase;
	}

	h1 {
		max-width: 10ch;
		margin: 0;
		font-size: clamp(3rem, 5.4vw, 4.8rem);
		line-height: 0.98;
	}

	h1 span {
		background: var(--hl-primary-gradient);
		background-clip: text;
		-webkit-text-fill-color: transparent;
	}

	.hero-description {
		max-width: 29rem;
		margin: var(--hl-space-4) 0 0;
		color: var(--hl-muted);
		font-size: var(--hl-font-size-lg);
	}

	.feature-chips {
		display: flex;
		flex-wrap: wrap;
		gap: var(--hl-space-2);
		margin: var(--hl-space-6) 0 0;
		padding: 0;
		list-style: none;
	}

	.guide-link {
		display: inline-flex;
		margin-top: var(--hl-space-4);
		font-weight: 700;
		text-decoration-thickness: 1px;
		text-underline-offset: 3px;
	}

	.feature-chips li {
		padding: var(--hl-space-2) var(--hl-space-3);
		border: 1px solid transparent;
		border-radius: 999px;
		font-size: var(--hl-font-size-sm);
		font-weight: 700;
	}

	.chip-streak {
		border-color: var(--hl-lemon-border) !important;
		background: var(--hl-lemon);
	}

	.chip-challenges {
		border-color: var(--hl-pink-border) !important;
		background: var(--hl-pink);
	}

	.chip-wearable {
		border-color: var(--hl-mint-border) !important;
		background: var(--hl-mint);
	}

	.hero-art {
		position: relative;
		width: min(100%, 34rem);
		height: 18rem;
		flex: 0 0 18rem;
		align-self: center;
		pointer-events: none;
	}

	.art-blob {
		position: absolute;
		border-radius: 50%;
		filter: blur(2px);
	}

	.blob-peach {
		right: 15%;
		bottom: 1.5rem;
		width: 15rem;
		height: 12rem;
		transform: rotate(-17deg);
		background: rgb(255 187 148 / 58%);
	}

	.blob-pink {
		right: 0;
		bottom: 5rem;
		width: 11rem;
		height: 10rem;
		background: rgb(255 159 207 / 48%);
	}

	.blob-lemon {
		right: 45%;
		bottom: 0;
		width: 9rem;
		height: 8rem;
		background: rgb(255 226 122 / 56%);
	}

	.mini-card {
		position: absolute;
		z-index: 1;
		display: grid;
		border: 2px solid rgb(255 255 255 / 68%);
		border-radius: 20px;
		box-shadow: 0 16px 35px rgb(129 69 55 / 14%);
		animation: float 5s ease-in-out infinite;
	}

	.streak-card {
		right: 37%;
		bottom: 5.3rem;
		width: 13.5rem;
		gap: var(--hl-space-2);
		padding: var(--hl-space-4);
		transform: rotate(-8deg);
		background: var(--hl-pink);
		animation-delay: -1.2s;
	}

	.mini-label {
		color: var(--hl-muted);
		font-size: 0.65rem;
		font-weight: 750;
		letter-spacing: 0.08em;
	}

	.streak-card strong {
		font-size: var(--hl-font-size-xl);
	}

	.streak-dots {
		display: flex;
		gap: 6px;
	}

	.streak-dots i {
		width: 14px;
		height: 14px;
		border-radius: 50%;
		background: var(--hl-pink-mid);
	}

	.ring-card {
		right: 4%;
		bottom: 2rem;
		width: 10.5rem;
		justify-items: center;
		gap: var(--hl-space-2);
		padding: var(--hl-space-3);
		transform: rotate(8deg);
		background: var(--hl-mint);
		animation-delay: -2.7s;
	}

	.progress-ring {
		display: grid;
		width: 5.5rem;
		aspect-ratio: 1;
		place-items: center;
		border: 9px solid var(--hl-mint-mid);
		border-right-color: var(--hl-mint-strong);
		border-radius: 50%;
		transform: rotate(-35deg);
	}

	.progress-ring span {
		transform: rotate(35deg);
		font-weight: 750;
	}

	.ring-card strong {
		font-size: var(--hl-font-size-sm);
	}

	.nice-sticker {
		position: absolute;
		z-index: 2;
		right: 25%;
		bottom: 1rem;
		padding: var(--hl-space-2) var(--hl-space-3);
		transform: rotate(-9deg);
		border: 2px solid rgb(255 255 255 / 80%);
		border-radius: 14px;
		background: var(--hl-lemon);
		box-shadow: 0 10px 24px rgb(129 69 55 / 15%);
		font-weight: 800;
		animation: float 4.4s ease-in-out -0.8s infinite;
	}

	.nice-sticker span {
		color: var(--hl-success);
	}

	@keyframes float {
		0%, 100% { translate: 0 0; }
		50% { translate: 0 -8px; }
	}

	.auth-card {
		width: 100%;
		padding: clamp(var(--hl-space-4), 3vw, var(--hl-space-8));
	}

	.auth-mode {
		margin-bottom: var(--hl-space-4);
	}

	.auth-error {
		justify-content: flex-start;
		margin: 0;
	}

	.auth-error svg {
		width: 1.25rem;
		height: 1.25rem;
		flex: 0 0 1.25rem;
		margin-top: 1px;
	}

	.auth-mode :global(.segmented-control legend) {
		position: absolute;
		width: 1px;
		height: 1px;
		overflow: hidden;
		clip: rect(0, 0, 0, 0);
		clip-path: inset(50%);
		white-space: nowrap;
	}

	form {
		display: grid;
		gap: var(--hl-space-3);
	}

	.form-heading h2 {
		margin: 0;
		font-size: var(--hl-font-size-2xl);
	}

	.form-heading p {
		margin: var(--hl-space-1) 0 0;
		color: var(--hl-muted);
	}

	.field {
		gap: 6px;
	}

	.field > label,
	.field-label {
		font-size: var(--hl-font-size-sm);
	}

	.field input {
		background: var(--hl-peach-soft);
	}

	.password-control {
		position: relative;
	}

	.password-control input {
		padding-right: 4.5rem;
	}

	.password-toggle {
		position: absolute;
		top: 50%;
		right: var(--hl-space-3);
		transform: translateY(-50%);
		padding: var(--hl-space-1);
		border: 0;
		background: transparent;
		color: var(--hl-primary-strong);
		font-size: var(--hl-font-size-sm);
		font-weight: 700;
		cursor: pointer;
	}

	.hint {
		margin: -2px 0 0;
	}

	.timezone-field-group {
		gap: 0;
	}

	.submit-button {
		width: 100%;
		margin-top: var(--hl-space-1);
	}

	.switch-prompt {
		margin: 0;
		color: var(--hl-muted);
		font-size: var(--hl-font-size-sm);
		text-align: center;
	}

	.switch-prompt button {
		padding: 0;
		border: 0;
		background: transparent;
		color: var(--hl-primary-strong);
		font: inherit;
		font-weight: 750;
		text-decoration: underline;
		cursor: pointer;
	}

	@media (max-width: 900px) {
		.onboarding {
			grid-template-columns: minmax(0, 0.95fr) minmax(320px, 1.05fr);
			gap: var(--hl-space-4);
		}

		.hero-art {
			transform: scale(0.85);
			transform-origin: bottom center;
		}
	}

	@media (max-width: 720px) {
		.onboarding {
			min-height: auto;
			grid-template-columns: minmax(0, 1fr);
			gap: var(--hl-space-3);
			padding: var(--hl-space-2) 0 var(--hl-space-8);
		}

		.hero {
			min-height: 0;
			padding: var(--hl-space-4);
			border: 1px solid rgb(255 217 204 / 70%);
			border-radius: var(--hl-radius-card);
			background:
				radial-gradient(ellipse at 92% 18%, rgb(255 159 207 / 45%), transparent 48%),
				radial-gradient(ellipse at 12% 100%, rgb(255 226 122 / 52%), transparent 48%),
				rgb(255 244 238 / 76%);
		}

		.hero-copy {
			max-width: 36rem;
		}

		.eyebrow {
			margin-bottom: var(--hl-space-1);
			font-size: 0.68rem;
		}

		h1 {
			max-width: 17ch;
			font-size: clamp(2rem, 7vw, 2.8rem);
			line-height: 1;
		}

		.hero-description {
			max-width: 32rem;
			margin-top: var(--hl-space-2);
			font-size: var(--hl-font-size-sm);
		}

		.feature-chips {
			gap: 6px;
			margin-top: var(--hl-space-3);
		}

		.feature-chips li {
			padding: 6px 10px;
			font-size: 0.7rem;
		}

		.hero-art {
			display: none;
		}

		.auth-card {
			padding: var(--hl-space-4);
		}
	}

	@media (prefers-reduced-motion: reduce) {
		.mini-card,
		.nice-sticker {
			animation: none;
		}
	}
</style>
