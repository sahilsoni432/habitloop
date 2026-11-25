import { HlActivitySummary } from './hl-activity-summary';
import { HlChallengeCard } from './hl-challenge-card';
import { HlPartnerTile } from './hl-partner-tile';
import { HlChartWidget } from './hl-chart-widget';

const components = [
	['hl-activity-summary', HlActivitySummary],
	['hl-challenge-card', HlChallengeCard],
	['hl-partner-tile', HlPartnerTile],
	['hl-chart-widget', HlChartWidget]
] as const;

for (const [name, component] of components) {
	if (!customElements.get(name)) customElements.define(name, component);
}
