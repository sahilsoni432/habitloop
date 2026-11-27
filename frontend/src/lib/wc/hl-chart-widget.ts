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
		svg { display: block; width: 100%; max-width: 980px; max-height: 220px; height: auto; }
		rect { fill: #3c72bd; }
		text { fill: #203047; text-anchor: middle; }
		.value { font-size: 14px; font-weight: 600; }
		.label { font-size: 12px; }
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
		const chartWidth = 980;
		const baseline = 170;
		const maxBarHeight = 120;
		const sidePadding = 24;
		const plotWidth = chartWidth - sidePadding * 2;
		const slotWidth = this.data.length > 0 ? plotWidth / this.data.length : 0;
		const barWidth = Math.min(34, slotWidth * 0.68);

		return html`
			<figure>
				<figcaption>${this.title}</figcaption>
				${this.data.length === 0
					? html`<p>No chart data available</p>`
					: svg`
							<svg viewBox="0 0 980 220" role="img" aria-label=${this.title}>
								<title>${this.title}</title>
								${this.data.map((item, index) => {
									const height = Math.max(0, item.value) / max * maxBarHeight;
									const center = sidePadding + index * slotWidth + slotWidth / 2;
									const x = center - barWidth / 2;
									return svg`
										<g
											@click=${() => this.select(item)}
											@keydown=${(event: KeyboardEvent) => this.onKeydown(event, item)}
											tabindex="0"
											role="button"
											aria-label=${`${item.label}: ${item.value}`}
										>
											<rect x=${x} y=${baseline - height} width=${barWidth} height=${height} />
											<text class="value" x=${center} y=${Math.max(16, baseline - height - 8)}>${item.value}</text>
											<text class="label" x=${center} y=${baseline + 26}>${item.label}</text>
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
