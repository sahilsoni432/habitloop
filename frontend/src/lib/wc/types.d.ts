import type { ChartDatum } from './hl-chart-widget';

declare global {
	interface HTMLElementTagNameMap {
		'hl-activity-summary': import('./hl-activity-summary').HlActivitySummary;
		'hl-challenge-card': import('./hl-challenge-card').HlChallengeCard;
		'hl-partner-tile': import('./hl-partner-tile').HlPartnerTile;
		'hl-chart-widget': import('./hl-chart-widget').HlChartWidget;
	}

	namespace JSX {
		interface IntrinsicElements {
			'hl-activity-summary': {
				heading?: string;
				completed?: number;
				target?: number;
				streak?: number;
				done?: number;
				missed?: number;
				completionRate?: number;
				currentStreak?: number;
				longestStreak?: number;
				schedule?: string;
				'onactivity-log'?: (event: CustomEvent<Record<string, never>>) => void;
			};
			'hl-challenge-card': {
				'challenge-id'?: string;
				title?: string;
				description?: string;
				participants?: number;
				'action-label'?: string;
				'action-disabled'?: boolean;
				'onchallenge-join'?: (event: CustomEvent<{ challengeId: string }>) => void;
			};
			'hl-partner-tile': {
				'partner-id'?: string;
				name?: string;
				connected?: boolean;
				'action-label'?: string;
				'onpartner-connect'?: (event: CustomEvent<{ partnerId: string }>) => void;
			};
			'hl-chart-widget': {
				title?: string;
				data?: ChartDatum[];
				'onchart-select'?: (event: CustomEvent<ChartDatum>) => void;
			};
		}
	}

	namespace svelteHTML {
		interface IntrinsicElements {
			'hl-activity-summary': {
				heading?: string;
				completed?: number;
				target?: number;
				streak?: number;
				done?: number;
				missed?: number;
				completionRate?: number;
				currentStreak?: number;
				longestStreak?: number;
				schedule?: string;
				'onactivity-log'?: (event: CustomEvent<Record<string, never>>) => void;
			};
			'hl-challenge-card': {
				'challenge-id'?: string;
				title?: string;
				description?: string;
				participants?: number;
				'action-label'?: string;
				'action-disabled'?: boolean;
				'onchallenge-join'?: (event: CustomEvent<{ challengeId: string }>) => void;
			};
			'hl-partner-tile': {
				'partner-id'?: string;
				name?: string;
				connected?: boolean;
				'action-label'?: string;
				'onpartner-connect'?: (event: CustomEvent<{ partnerId: string }>) => void;
			};
			'hl-chart-widget': {
				title?: string;
				data?: ChartDatum[];
				'onchart-select'?: (event: CustomEvent<ChartDatum>) => void;
			};
		}
	}
}

export {};
