<script lang="ts">
	import type { PageProps } from './$types';

	let { data }: PageProps = $props();

	const startSteps = [
		{
			title: 'Create a habit',
			description: 'Pick a small routine and choose when you want to do it.',
			href: '/dashboard',
			link: 'Create your first habit',
			pastel: 'peach'
		},
		{
			title: 'Log Done or Missed',
			description: 'Check in honestly each day. Every log helps you see your patterns.',
			href: '/dashboard',
			link: 'Go to your habits',
			pastel: 'mint'
		},
		{
			title: 'Create or join a challenge',
			description: 'Make a friendly challenge or join one with an invite code.',
			href: '/challenges',
			link: 'Explore challenges',
			pastel: 'pink'
		},
		{
			title: 'Connect a wearable',
			description: 'Link a provider, then send a demo event to see the connection in action.',
			href: '/integrations',
			link: 'Connect a device',
			pastel: 'sky'
		},
		{
			title: 'Accept a recommendation',
			description: 'Get a timing or frequency idea based on your logs. You choose what to do.',
			href: '/recommendations',
			link: 'See your ideas',
			pastel: 'lemon'
		}
	] as const;

	const features = [
		{
			title: 'Habits & logging',
			description: 'Build a routine that fits your life, then mark each check-in Done or Missed.',
			detail: 'Your own small steps are the point — there is no perfect streak to maintain.',
			pastel: 'peach'
		},
		{
			title: 'Streaks & analytics',
			description: 'See current and best streaks, completion rates and activity trends.',
			detail: 'Simple summaries turn your check-ins into a clearer picture of your progress.',
			pastel: 'mint'
		},
		{
			title: 'Challenges',
			description: 'Create public or private challenges, invite people, and track progress together.',
			detail: 'Progress fills automatically from linked habits, and members can use Log today.',
			pastel: 'sky'
		},
		{
			title: 'Integrations',
			description: 'Link a wearable provider, use its one-time ingest key, and try demo events.',
			detail: 'You can revoke a connection whenever you want.',
			pastel: 'pink'
		},
		{
			title: 'Recommendations',
			description: 'Get ideas to adjust habit timing or frequency as your patterns emerge.',
			detail: 'Accept or dismiss each idea — recommendations never change your schedule on their own.',
			pastel: 'lemon'
		}
	] as const;

	const labels = [
		{ name: 'Done today', description: 'You logged this habit as done for today.' },
		{ name: 'Missed today', description: 'You recorded that you missed this habit today.' },
		{ name: 'Completed', description: 'This habit has been marked complete and is no longer active.' },
		{
			name: 'Upcoming / Active / Finished',
			description: 'A challenge has not started yet, is within its dates, or has ended.'
		},
		{
			name: 'Revoked',
			description: 'The integration is disconnected; its old connection record is kept for reference.'
		}
	] as const;

	const glossary = [
		{ term: 'Workspace', definition: 'Your private HabitLoop space for your account and community.' },
		{ term: 'Habit', definition: 'A routine you want to practice on a schedule.' },
		{ term: 'Log', definition: 'A check-in that records Done or Missed for a habit.' },
		{ term: 'Streak', definition: 'A run of consecutive days with a Done check-in.' },
		{ term: 'Completion %', definition: 'The share of logged opportunities marked Done over a period.' },
		{ term: 'Invite code', definition: 'A code shared by a challenge member so you can join.' },
		{ term: 'Ingest key', definition: 'A secret shown only once that authorizes incoming integration events.' }
	] as const;

	const faqs = [
		{
			question: 'Why do some numbers update after a few seconds?',
			answer:
				'Activity check-ins appear right away, while analytics and challenge totals may take a few seconds to catch up.'
		},
		{
			question: 'How does HabitLoop use my timezone?',
			answer:
				'Your profile timezone helps HabitLoop decide which local day a check-in belongs to and show schedules at the right time.'
		},
		{
			question: 'What happens if I delete a habit linked to a challenge?',
			answer:
				'The habit is soft-deleted and its existing logs are kept. Challenge membership is a separate record, so deleting the habit does not delete the challenge; visit Challenges to manage or leave it.'
		},
		{
			question: 'Can other workspaces see my information?',
			answer:
				'No. Workspaces are separate. Challenge details are visible according to their public or private setting and membership; your account data is not shared across workspaces.'
		}
	] as const;
</script>

<svelte:head>
	<title>HabitLoop guide</title>
	<meta
		name="description"
		content="A friendly guide to habits, challenges, integrations and recommendations in HabitLoop."
	/>
</svelte:head>

<div class="guide-page">
	<section class="guide-hero card pastel-peach" aria-labelledby="guide-title">
		<div>
			<p class="eyebrow">Your friendly field guide</p>
			<h1 id="guide-title">A little guide to <span class="gradient-word">HabitLoop</span></h1>
			<p class="hero-copy">
				HabitLoop helps you build habits, celebrate the little wins, and keep each other going
				through friendly challenges and useful insights.
			</p>
		</div>
		<a class="btn btn-primary hero-cta" href={data.session ? '/dashboard' : '/onboarding?mode=signup'}>
			{data.session ? 'Go to your dashboard' : 'Get started'}
		</a>
	</section>

	<nav class="guide-toc" aria-label="On this page">
		<a href="#get-started">Get started</a>
		<a href="#features">Features</a>
		<a href="#labels">Labels</a>
		<a href="#glossary">Glossary</a>
		<a href="#faq">FAQ</a>
	</nav>

	<section id="get-started" class="guide-section" aria-labelledby="steps-title">
		<div class="section-heading">
			<p class="eyebrow">Your next small step</p>
			<h2 id="steps-title">Get started in 5 steps</h2>
			<p>Start simple, then explore the parts that make your routine feel more connected.</p>
		</div>
		<ol class="steps-grid">
			{#each startSteps as step, index}
				<li class={`card pastel-${step.pastel} step-card`}>
					<span class="step-number" aria-hidden="true">{index + 1}</span>
					<h3>{step.title}</h3>
					<p>{step.description}</p>
					<a class="btn btn-secondary btn-sm" href={step.href}>{step.link}</a>
				</li>
			{/each}
		</ol>
	</section>

	<section id="features" class="guide-section" aria-labelledby="features-title">
		<div class="section-heading">
			<p class="eyebrow">A few things to explore</p>
			<h2 id="features-title">Made for progress, not perfection</h2>
		</div>
		<div class="feature-grid">
			{#each features as feature}
				<article class={`card pastel-${feature.pastel} feature-card`}>
					<h3>{feature.title}</h3>
					<p>{feature.description}</p>
					<p class="feature-detail">{feature.detail}</p>
				</article>
			{/each}
		</div>
	</section>

	<section id="labels" class="guide-section" aria-labelledby="labels-title">
		<div class="section-heading">
			<p class="eyebrow">The quick decode</p>
			<h2 id="labels-title">What the labels mean</h2>
		</div>
		<dl class="card pastel-mint definition-list">
			{#each labels as item}
				<div>
					<dt>{item.name}</dt>
					<dd>{item.description}</dd>
				</div>
			{/each}
		</dl>
	</section>

	<section id="glossary" class="guide-section" aria-labelledby="glossary-title">
		<div class="section-heading">
			<p class="eyebrow">Tiny dictionary</p>
			<h2 id="glossary-title">HabitLoop glossary</h2>
		</div>
		<dl class="glossary-grid">
			{#each glossary as item, index}
				<div class={`card pastel-${['peach', 'mint', 'sky', 'pink', 'lemon'][index % 5]} glossary-card`}>
					<dt>{item.term}</dt>
					<dd>{item.definition}</dd>
				</div>
			{/each}
		</dl>
	</section>

	<section id="faq" class="guide-section" aria-labelledby="faq-title">
		<div class="section-heading">
			<p class="eyebrow">Good to know</p>
			<h2 id="faq-title">Frequently asked questions</h2>
		</div>
		<div class="faq-list">
			{#each faqs as item, index}
				<details class={`card pastel-${['peach', 'sky', 'mint', 'pink'][index]} faq-item`}>
					<summary>{item.question}</summary>
					<p>{item.answer}</p>
				</details>
			{/each}
		</div>
	</section>
</div>

<style>
	.guide-page {
		display: grid;
		gap: var(--hl-space-8);
	}

	.guide-hero {
		display: flex;
		align-items: center;
		justify-content: space-between;
		gap: var(--hl-space-6);
		padding: clamp(var(--hl-space-6), 5vw, var(--hl-space-12));
	}

	.eyebrow {
		margin: 0 0 var(--hl-space-2);
		color: var(--hl-primary-strong);
		font-size: var(--hl-font-size-sm);
		font-weight: 750;
		letter-spacing: 0.08em;
		text-transform: uppercase;
	}

	.guide-hero h1 {
		max-width: 16ch;
		margin: 0;
	}

	.hero-copy {
		max-width: 42rem;
		margin: var(--hl-space-4) 0 0;
		color: var(--hl-muted);
		font-size: var(--hl-font-size-lg);
	}

	.hero-cta {
		flex: 0 0 auto;
	}

	.guide-toc {
		position: sticky;
		z-index: 5;
		top: 84px;
		display: flex;
		width: fit-content;
		max-width: 100%;
		gap: var(--hl-space-2);
		overflow-x: auto;
		padding: var(--hl-space-2);
		border: 1px solid var(--hl-peach-border);
		border-radius: 999px;
		background: rgb(255 248 243 / 94%);
		box-shadow: 0 5px 16px rgb(129 69 55 / 10%);
		backdrop-filter: blur(14px);
		scrollbar-width: none;
	}

	.guide-toc::-webkit-scrollbar {
		display: none;
	}

	.guide-toc a {
		flex: 0 0 auto;
		padding: var(--hl-space-2) var(--hl-space-3);
		border-radius: 999px;
		color: var(--hl-primary-strong);
		font-size: var(--hl-font-size-sm);
		font-weight: 700;
		text-decoration: none;
		white-space: nowrap;
	}

	.guide-toc a:hover {
		background: var(--hl-primary-soft);
	}

	.guide-section {
		display: grid;
		gap: var(--hl-space-4);
		scroll-margin-top: 150px;
	}

	.section-heading h2 {
		margin: 0;
	}

	.section-heading > p:last-child {
		margin: var(--hl-space-2) 0 0;
		color: var(--hl-muted);
	}

	.steps-grid,
	.feature-grid,
	.glossary-grid {
		display: grid;
		grid-template-columns: repeat(5, minmax(0, 1fr));
		gap: var(--hl-space-3);
		margin: 0;
		padding: 0;
		list-style: none;
	}

	.step-card,
	.feature-card,
	.glossary-card {
		display: flex;
		min-width: 0;
		flex-direction: column;
		align-items: flex-start;
		gap: var(--hl-space-2);
	}

	.step-number {
		display: grid;
		width: 2.5rem;
		height: 2.5rem;
		place-items: center;
		border: 2px solid currentColor;
		border-radius: 50%;
		font-family: 'Bricolage Grotesque Variable', sans-serif;
		font-size: var(--hl-font-size-lg);
		font-weight: 800;
	}

	.step-card h3,
	.feature-card h3 {
		margin: var(--hl-space-1) 0 0;
	}

	.step-card p,
	.feature-card p {
		margin: 0;
		color: var(--hl-text);
	}

	.step-card .btn {
		margin-top: auto;
	}

	.feature-grid {
		grid-template-columns: repeat(3, minmax(0, 1fr));
	}

	.feature-detail {
		padding-top: var(--hl-space-2);
		color: var(--hl-muted) !important;
		font-size: var(--hl-font-size-sm);
	}

	.definition-list {
		display: grid;
		grid-template-columns: repeat(2, minmax(0, 1fr));
		gap: var(--hl-space-3) var(--hl-space-6);
		margin: 0;
	}

	.definition-list dt,
	.glossary-card dt {
		font-weight: 800;
	}

	.definition-list dd,
	.glossary-card dd {
		margin: var(--hl-space-1) 0 0;
		color: var(--hl-muted);
	}

	.glossary-grid {
		grid-template-columns: repeat(4, minmax(0, 1fr));
	}

	.glossary-card {
		gap: 0;
	}

	.faq-list {
		display: grid;
		grid-template-columns: repeat(2, minmax(0, 1fr));
		gap: var(--hl-space-3);
	}

	.faq-item {
		align-self: start;
	}

	.faq-item summary {
		min-height: 2.5rem;
		font-weight: 750;
		cursor: pointer;
	}

	.faq-item p {
		margin: var(--hl-space-3) 0 0;
		color: var(--hl-muted);
	}

	@media (max-width: 900px) {
		.steps-grid {
			grid-template-columns: repeat(3, minmax(0, 1fr));
		}

		.glossary-grid {
			grid-template-columns: repeat(3, minmax(0, 1fr));
		}
	}

	@media (max-width: 640px) {
		.guide-page {
			gap: var(--hl-space-6);
		}

		.guide-hero {
			align-items: flex-start;
			flex-direction: column;
			gap: var(--hl-space-4);
			padding: var(--hl-space-4);
		}

		.guide-hero h1 {
			font-size: clamp(2.1rem, 9vw, 2.7rem);
		}

		.hero-copy {
			font-size: var(--hl-font-size-base);
		}

		.guide-toc {
			top: 68px;
			width: 100%;
		}

		.guide-section {
			scroll-margin-top: 120px;
		}

		.steps-grid,
		.feature-grid,
		.definition-list,
		.glossary-grid,
		.faq-list {
			grid-template-columns: minmax(0, 1fr);
		}

		.step-card .btn {
			margin-top: var(--hl-space-2);
		}
	}
</style>
