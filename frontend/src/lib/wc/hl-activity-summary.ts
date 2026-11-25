import { LitElement, css, html } from 'lit';

export class HlActivitySummary extends LitElement {
	static properties = {
		heading: { type: String },
		completed: { type: Number },
		target: { type: Number },
		streak: { type: Number }
	};

	static styles = css`
		:host { display: block; }
		article { border: 1px solid #d5deeb; border-radius: 0.75rem; padding: 1rem; }
		h2 { margin: 0 0 0.75rem; font-size: 1.1rem; }
		button { margin-top: 0.75rem; }
	`;

	declare heading: string;
	declare completed: number;
	declare target: number;
	declare streak: number;

	constructor() {
		super();
		this.heading = 'Activity summary';
		this.completed = 0;
		this.target = 0;
		this.streak = 0;
	}

	render() {
		return html`
			<article>
				<h2>${this.heading}</h2>
				<p>${this.completed} of ${this.target} habits completed today</p>
				<p>${this.streak} day streak</p>
				<button type="button" @click=${this.logActivity}>Log activity</button>
			</article>
		`;
	}

	private logActivity() {
		this.dispatchEvent(
			new CustomEvent('activity-log', { detail: {}, bubbles: true, composed: true })
		);
	}
}
