<script lang="ts">
	import { enhance } from '$app/forms';
	import type { PageProps } from './$types';

	let { form }: PageProps = $props();
</script>

<svelte:head>
	<title>Sign in | HabitLoop</title>
</svelte:head>

<section class="onboarding">
	<h1>Welcome to HabitLoop</h1>
	<p>Build better routines with your community.</p>

	{#if form?.error}
		<p class="error" role="alert">{form.error}</p>
	{/if}

	<div class="forms">
		<form method="POST" action="?/login" use:enhance>
			<h2>Log in</h2>
			<label for="login-tenant">Workspace slug</label>
			<input id="login-tenant" name="tenantSlug" required pattern="[a-z0-9-]+" />
			<label for="login-email">Email</label>
			<input id="login-email" type="email" name="email" autocomplete="email" required />
			<label for="login-password">Password</label>
			<input
				id="login-password"
				type="password"
				name="password"
				autocomplete="current-password"
				required
			/>
			<button type="submit">Log in</button>
		</form>

		<form method="POST" action="?/signup" use:enhance>
			<h2>Create account</h2>
			<label for="signup-tenant">Workspace slug</label>
			<input id="signup-tenant" name="tenantSlug" required pattern="[a-z0-9-]+" />
			<label for="signup-tenant-name">Workspace name</label>
			<input id="signup-tenant-name" name="tenantName" />
			<label for="signup-name">Your name</label>
			<input id="signup-name" name="displayName" autocomplete="name" required />
			<label for="signup-email">Email</label>
			<input id="signup-email" type="email" name="email" autocomplete="email" required />
			<label for="signup-password">Password</label>
			<input
				id="signup-password"
				type="password"
				name="password"
				autocomplete="new-password"
				minlength="8"
				required
			/>
			<label for="signup-timezone">Timezone</label>
			<input id="signup-timezone" name="timezone" value="UTC" required />
			<button type="submit">Create account</button>
		</form>
	</div>
</section>

<style>
	.onboarding {
		max-width: 64rem;
		margin: 0 auto;
	}

	.forms {
		display: grid;
		grid-template-columns: repeat(auto-fit, minmax(17rem, 1fr));
		gap: 1.5rem;
		margin-top: 2rem;
	}

	form {
		display: grid;
		gap: 0.6rem;
		padding: 1.25rem;
		background: white;
		border: 1px solid #d5deeb;
		border-radius: 0.75rem;
	}

	h2 {
		margin: 0 0 0.5rem;
	}

	input {
		border: 1px solid #aebbd0;
		border-radius: 0.35rem;
		padding: 0.6rem;
	}

	.error {
		padding: 0.75rem;
		background: #fff0ee;
		color: #8c241a;
		border-radius: 0.4rem;
	}
</style>
