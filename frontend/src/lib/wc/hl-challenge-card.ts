import { LitElement, css, html } from 'lit';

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
		article { border: 1px solid #d5deeb; border-radius: 0.75rem; padding: 1rem; }
		h2 { margin: 0 0 0.5rem; font-size: 1.1rem; }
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
			<article>
				<h2>${this.title}</h2>
				<p>${this.description}</p>
				<p>${this.participants} participants</p>
				<button type="button" ?disabled=${this.actionDisabled} @click=${this.join}>
					${this.actionLabel}
				</button>
			</article>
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
