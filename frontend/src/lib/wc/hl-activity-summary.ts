import { LitElement, css, html } from 'lit';

export class HlActivitySummary extends LitElement {
	static properties = {
		heading: { type: String },
		completed: { type: Number },
		target: { type: Number },
		streak: { type: Number },
		done: { type: Number },
		missed: { type: Number },
		completionRate: { type: Number },
		currentStreak: { type: Number },
		longestStreak: { type: Number },
		schedule: { type: String }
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
	declare done: number;
	declare missed: number;
	declare completionRate: number;
	declare currentStreak: number;
	declare longestStreak: number;
	declare schedule: string;

	constructor() {
		super();
		this.heading = 'Activity summary';
		this.completed = 0;
		this.target = 0;
		this.streak = 0;
		this.done = 0;
		this.missed = 0;
		this.completionRate = 0;
		this.currentStreak = 0;
		this.longestStreak = 0;
		this.schedule = 'No schedule';
	}

	render() {
		return html`
			<article>
				<h2>${this.heading}</h2>
				<p>${this.done} done | ${this.missed} missed</p>
				<p>${Math.round(this.completionRate * 100)}% completion</p>
				<p>${this.currentStreak} day current streak | ${this.longestStreak} day longest streak</p>
				<p>Schedule: ${this.schedule}</p>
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
