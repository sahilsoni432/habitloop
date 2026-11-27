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
		figure { margin: 0; }
		figcaption { font-weight: 700; margin-bottom: 0.75rem; }
		svg { display: block; width: 100%; max-width: 980px; height: auto; overflow: visible; }
		.mobile-chart { display: none; }
		.gridline { stroke: var(--hl-sky-border, #b9defa); stroke-dasharray: 4 6; stroke-width: 1; opacity: 0.65; }
		.bar { fill: var(--bar-gradient); }
		.bar.today { filter: drop-shadow(0 0 5px rgb(255 95 143 / 38%)); }
		text { fill: var(--hl-text, #2a1a1f); text-anchor: middle; }
		.value { font-size: 14px; font-weight: 700; }
		.label { font-size: 16px; }
		.today-label { fill: var(--hl-primary-strong, #c2362b); font-size: 11px; font-weight: 700; }
		.empty { margin: 0; color: var(--hl-muted, #7a6066); }
		@media (max-width: 640px) {
			.desktop-chart { display: none; }
			.mobile-chart { display: block; }
			.label { font-size: 13px; }
		}
		@media (min-width: 641px) and (max-width: 800px) {
			.label { font-size: 19px; }
		}
	`;

	declare title: string;
	declare data: ChartDatum[];

	constructor() {
		super();
		this.title = 'Activity trends';
		this.data = [];
	}

	render() {
		const hasValues = this.data.some(({ value }) => value > 0);

		return html`
			<div>
				<figcaption>${this.title}</figcaption>
				${!hasValues
					? html`<p class="empty">Your first ✓ will show up here</p>`
					: html`${this.renderChart(this.data, 'desktop-chart', 'desktop')}
						${this.renderChart(this.data.slice(-7), 'mobile-chart', 'mobile', true)}`}
			</div>
		`;
	}

	private renderChart(data: ChartDatum[], chartClass: string, suffix: string, compact = false) {
		const max = Math.max(1, ...data.map(({ value }) => Math.max(0, value)));
		const chartWidth = compact ? 350 : 980;
		const baseline = 170;
		const maxBarHeight = 120;
		const sidePadding = compact ? 16 : 24;
		const plotWidth = chartWidth - sidePadding * 2;
		const slotWidth = data.length > 0 ? plotWidth / data.length : 0;
		const barWidth = Math.min(34, slotWidth * 0.68);

		return svg`
							<svg class=${chartClass} viewBox=${`0 0 ${chartWidth} 220`} role="img" aria-label=${this.title}>
								<title>${this.title}</title>
								<defs>
									<linearGradient id="hl-chart-gradient-${suffix}" x1="0" x2="0.9" y1="0" y2="1">
										<stop offset="0" stop-color="var(--hl-primary, #ff7a59)" />
										<stop offset="1" stop-color="var(--hl-accent, #ff6fb5)" />
									</linearGradient>
								</defs>
								${[0, 1, 2, 3].map((line) => svg`
									<line class="gridline" x1=${sidePadding} x2=${chartWidth - sidePadding} y1=${baseline - line * 40} y2=${baseline - line * 40} />
								`)}
								${data.map((item, index) => {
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
											<rect class=${index === data.length - 1 ? 'bar today' : 'bar'} style=${`--bar-gradient: url(#hl-chart-gradient-${suffix})`} x=${x} y=${baseline - height} width=${barWidth} height=${height} rx=${barWidth / 2} />
											${item.value > 0 ? svg`<text class="value" x=${center} y=${Math.max(16, baseline - height - 8)}>${item.value}</text>` : ''}
											${index === data.length - 1 ? svg`<text class="today-label" x=${center} y="14">Today</text>` : ''}
											<text class="label" x=${center} y=${baseline + 26}>${item.label}</text>
										</g>
									`;
								})}
							</svg>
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
