import { LitElement, css, html } from 'lit';

export class HlPartnerTile extends LitElement {
	static properties = {
		partnerId: { type: String, attribute: 'partner-id' },
		name: { type: String },
		connected: { type: Boolean, reflect: true },
		actionLabel: { type: String, attribute: 'action-label' }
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
		.btn:hover { transform: translateY(-2px); box-shadow: 0 8px 18px rgb(255 122 89 / 24%); }
		.btn:active { transform: translateY(1px) scale(0.97); }
		.btn:focus-visible { outline: none; box-shadow: var(--hl-focus-ring, 0 0 0 3px rgb(255 122 89 / 30%)); }
		.status { display: inline-flex; margin: 0 0 0.75rem; }
		.connected { border-radius: 999px; padding: 3px 9px; background: var(--hl-mint, #d9f9ec); color: var(--hl-mint-strong, #0f9f6e); font-size: 0.8rem; font-weight: 700; }
		.disconnected { border-radius: 999px; padding: 3px 9px; background: var(--hl-sky, #dff1ff); color: var(--hl-muted, #7a6066); font-size: 0.8rem; font-weight: 700; }
		.icon { display: grid; width: 2.5rem; height: 2.5rem; place-items: center; margin-bottom: 0.5rem; border-radius: 50%; background: var(--hl-peach, #ffe8da); font-size: 1.2rem; }
		@media (prefers-reduced-motion: reduce) {
			.btn { transition: none; }
			.btn:hover, .btn:active { transform: none; }
		}
	`;

	declare partnerId: string;
	declare name: string;
	declare connected: boolean;
	declare actionLabel: string;

	constructor() {
		super();
		this.partnerId = '';
		this.name = 'Partner';
		this.connected = false;
		this.actionLabel = 'Connect partner';
	}

	render() {
		return html`
			<div>
				<span class="icon" aria-hidden="true">⌚</span>
				<h2>${this.name}</h2>
				<span class="status ${this.connected ? 'connected' : 'disconnected'}">${this.connected ? 'Connected' : 'Not connected'}</span>
				<button class="btn btn-primary" type="button" @click=${this.connect}>${this.actionLabel}</button>
			</div>
		`;
	}

	private connect() {
		this.dispatchEvent(
			new CustomEvent('partner-connect', {
				detail: { partnerId: this.partnerId },
				bubbles: true,
				composed: true
			})
		);
	}
}
