import { LitElement, css, html, svg } from 'lit';

export interface ChartDatum {
	label: string;
	value: number;
}

export class HlChartWidget extends LitElement {
	static properties = {
		title: { type: String },
		data: { attribute: false }
	};

	static styles = css`
		:host { display: block; }
		figure { border: 1px solid #d5deeb; border-radius: 0.75rem; margin: 0; padding: 1rem; }
		figcaption { font-weight: 600; margin-bottom: 0.75rem; }
		svg { display: block; max-width: 100%; }
		rect { fill: #3c72bd; }
		text { fill: #203047; font-size: 10px; }
	`;

	declare title: string;
	declare data: ChartDatum[];

	constructor() {
		super();
		this.title = 'Activity trends';
		this.data = [];
	}

	render() {
		const max = Math.max(1, ...this.data.map(({ value }) => Math.max(0, value)));
		const barWidth = this.data.length > 0 ? 240 / this.data.length : 0;

		return html`
			<figure>
				<figcaption>${this.title}</figcaption>
				${this.data.length === 0
					? html`<p>No chart data available</p>`
					: svg`
							<svg viewBox="0 0 260 140" role="img" aria-label=${this.title}>
								${this.data.map((item, index) => {
									const height = Math.max(0, item.value) / max * 100;
									const x = 10 + index * barWidth;
									return svg`
										<g
											@click=${() => this.select(item)}
											@keydown=${(event: KeyboardEvent) => this.onKeydown(event, item)}
											tabindex="0"
											role="button"
											aria-label=${`${item.label}: ${item.value}`}
										>
											<rect x=${x} y=${110 - height} width=${Math.max(1, barWidth - 8)} height=${height} />
											<text x=${x} y="128">${item.label}</text>
										</g>
									`;
								})}
							</svg>
						`}
			</figure>
		`;
	}

	private onKeydown(event: KeyboardEvent, datum: ChartDatum) {
		if (event.key === 'Enter' || event.key === ' ') {
			event.preventDefault();
			this.select(datum);
		}
	}

	private select(datum: ChartDatum) {
		this.dispatchEvent(
			new CustomEvent('chart-select', {
				detail: datum,
				bubbles: true,
				composed: true
			})
		);
	}
}
