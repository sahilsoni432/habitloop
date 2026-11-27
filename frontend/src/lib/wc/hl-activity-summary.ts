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
		h2 {
			margin: 0 0 0.35rem;
			font-family: 'Bricolage Grotesque Variable', 'Inter Variable', system-ui, sans-serif;
			font-size: 1.1rem;
		}
		p { margin: 0.2rem 0; }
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
			<div>
				<h2>${this.heading}</h2>
				<p>${this.done} done | ${this.missed} missed</p>
				<p>${Math.round(this.completionRate * 100)}% completion</p>
				<p>${this.currentStreak} day current streak | ${this.longestStreak} day longest streak</p>
				<p>Schedule: ${this.schedule}</p>
			</div>
		`;
	}
}
