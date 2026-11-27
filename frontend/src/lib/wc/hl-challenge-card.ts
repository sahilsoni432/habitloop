import { LitElement, css, html } from 'lit';
import { pluralizeCount } from '../community';

export class HlChallengeCard extends LitElement {
	static properties = {
		challengeId: { type: String, attribute: 'challenge-id' },
		title: { type: String },
		description: { type: String },
		participants: { type: Number },
		actionLabel: { type: String, attribute: 'action-label' },
		actionDisabled: { type: Boolean, attribute: 'action-disabled' }
	};

	static styles = css`
		:host { display: block; }
		h2 {
			margin: 0 0 0.5rem;
			font-family: 'Bricolage Grotesque Variable', 'Inter Variable', system-ui, sans-serif;
			font-size: 1.1rem;
		}
		.btn {
			min-height: 2.5rem;
			padding: var(--hl-space-2, 8px) var(--hl-space-4, 16px);
			border: 0;
			border-radius: 999px;
			background: var(--hl-primary-gradient, linear-gradient(135deg, #ff9a5a, #ff5f8f));
			color: #2a1a1f;
			font: inherit;
			font-weight: 700;
			cursor: pointer;
			transition: box-shadow 160ms ease, transform 160ms ease;
		}
		.btn:hover:not(:disabled) { transform: translateY(-2px); box-shadow: 0 8px 18px rgb(255 122 89 / 24%); }
		.btn:active:not(:disabled) { transform: translateY(1px) scale(0.97); }
		.btn:focus-visible { outline: none; box-shadow: var(--hl-focus-ring, 0 0 0 3px rgb(255 122 89 / 30%)); }
		.btn:disabled {
			transform: none;
			background: #f5c2a8;
			color: #2a1a1f;
			opacity: 1;
			cursor: not-allowed;
			box-shadow: none;
		}
		p { margin: 0.35rem 0; }
		@media (prefers-reduced-motion: reduce) {
			.btn { transition: none; }
			.btn:hover:not(:disabled), .btn:active:not(:disabled) { transform: none; }
		}
	`;

	declare challengeId: string;
	declare title: string;
	declare description: string;
	declare participants: number;
	declare actionLabel: string;
	declare actionDisabled: boolean;

	constructor() {
		super();
		this.challengeId = '';
		this.title = 'Challenge';
		this.description = '';
		this.participants = 0;
		this.actionLabel = 'Join challenge';
		this.actionDisabled = false;
	}

	render() {
		return html`
			<div>
				<h2>${this.title}</h2>
				<p>${this.description}</p>
				<p>${pluralizeCount(this.participants, 'participant')}</p>
				<button class="btn btn-primary" type="button" ?disabled=${this.actionDisabled} @click=${this.join}>
					${this.actionLabel}
				</button>
			</div>
		`;
	}

	private join() {
		this.dispatchEvent(
			new CustomEvent('challenge-join', {
				detail: { challengeId: this.challengeId },
				bubbles: true,
				composed: true
			})
		);
	}
}
