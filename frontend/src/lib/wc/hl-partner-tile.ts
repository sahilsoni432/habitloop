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
		article { border: 1px solid #d5deeb; border-radius: 0.75rem; padding: 1rem; }
		h2 { margin: 0 0 0.75rem; font-size: 1.1rem; }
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
			<article>
				<h2>${this.name}</h2>
				<p>${this.connected ? 'Connected' : 'Not connected'}</p>
				<button type="button" @click=${this.connect}>${this.actionLabel}</button>
			</article>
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
