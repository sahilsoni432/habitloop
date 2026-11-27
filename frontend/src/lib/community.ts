export type FormParseResult<T> = { ok: true; value: T } | { ok: false; error: string };

export const INTEGRATION_PROVIDERS = ['DEMO_WEARABLE', 'FITBIT', 'GARMIN', 'PARTNER_APP'] as const;

export interface CreateChallengePayload {
	name: string;
	description: string;
	visibility: 'PUBLIC' | 'PRIVATE';
	startDate: string;
	endDate: string;
	activityId: string;
}

export interface ChallengeJoinValues {
	challengeId: string;
	activityId: string;
}

export interface AcceptInviteValues {
	code: string;
	activityId: string;
}

export interface IntegrationLinkValues {
	provider: (typeof INTEGRATION_PROVIDERS)[number];
	activityId: string;
}

export interface ScheduleDisplay {
	frequency: string;
	daysOfWeek: number[];
	preferredTime: string;
	timezone: string;
}

export function formatTime(time: string | Date): string {
	if (time instanceof Date) {
		if (Number.isNaN(time.getTime())) {
			throw new Error('Cannot format an invalid date as a time.');
		}
		return new Intl.DateTimeFormat('en-GB', {
			hour: '2-digit',
			minute: '2-digit',
			hour12: false
		}).format(time);
	}

	const match = /^([01]\d|2[0-3]):([0-5]\d)(?::[0-5]\d(?:\.\d+)?)?$/.exec(time);
	if (!match) throw new Error('Time must be a valid HH:mm or HH:mm:ss value.');
	return `${match[1]}:${match[2]}`;
}

export interface RecommendationStatusItem {
	status: 'PENDING' | 'ACCEPTED' | 'DISMISSED';
}

function readText(formData: FormData, key: string): string {
	const value = formData.get(key);
	return typeof value === 'string' ? value.trim() : '';
}

function validDate(value: string): boolean {
	if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
	const date = new Date(`${value}T00:00:00.000Z`);
	return !Number.isNaN(date.valueOf()) && date.toISOString().slice(0, 10) === value;
}

export function parseCreateChallengeForm(formData: FormData): FormParseResult<CreateChallengePayload> {
	const name = readText(formData, 'name');
	const description = readText(formData, 'description');
	const visibility = readText(formData, 'visibility');
	const startDate = readText(formData, 'startDate');
	const endDate = readText(formData, 'endDate');
	const activityId = readText(formData, 'activityId');

	if (!name) return { ok: false, error: 'Challenge name is required.' };
	if (visibility !== 'PUBLIC' && visibility !== 'PRIVATE') {
		return { ok: false, error: 'Choose a valid challenge visibility.' };
	}
	if (!validDate(startDate) || !validDate(endDate) || endDate < startDate) {
		return { ok: false, error: 'Choose valid start and end dates, with the end date on or after the start date.' };
	}
	if (!activityId) return { ok: false, error: 'Choose an activity for this challenge.' };

	return { ok: true, value: { name, description, visibility, startDate, endDate, activityId } };
}

export function parseChallengeJoinForm(formData: FormData): FormParseResult<ChallengeJoinValues> {
	const challengeId = readText(formData, 'challengeId');
	const activityId = readText(formData, 'activityId');
	if (!challengeId) return { ok: false, error: 'Challenge ID is missing.' };
	if (!activityId) return { ok: false, error: 'Choose an activity to join with.' };
	return { ok: true, value: { challengeId, activityId } };
}

export function parseAcceptInviteForm(formData: FormData): FormParseResult<AcceptInviteValues> {
	const code = readText(formData, 'code');
	const activityId = readText(formData, 'activityId');
	if (!code) return { ok: false, error: 'Invite code is required.' };
	if (!activityId) return { ok: false, error: 'Choose an activity to join with.' };
	return { ok: true, value: { code, activityId } };
}

export function parseIntegrationLinkForm(formData: FormData): FormParseResult<IntegrationLinkValues> {
	const provider = readText(formData, 'provider');
	const activityId = readText(formData, 'activityId');
	const supportedProvider = INTEGRATION_PROVIDERS.find((candidate) => candidate === provider);
	if (!supportedProvider) {
		return { ok: false, error: 'Choose a supported integration provider.' };
	}
	if (!activityId) return { ok: false, error: 'Choose an activity for this integration.' };
	return { ok: true, value: { provider: supportedProvider, activityId } };
}

export function parseFormId(formData: FormData, field: string, label: string): FormParseResult<string> {
	const value = readText(formData, field);
	return value ? { ok: true, value } : { ok: false, error: `${label} is missing.` };
}

const WEEKDAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];

export function formatSchedule(schedule: ScheduleDisplay): string {
	const days = schedule.daysOfWeek
		.map((day) => WEEKDAYS[day - 1])
		.filter((day): day is string => Boolean(day));
	const label =
		schedule.frequency === 'DAILY'
			? 'Every day'
			: days.join(', ') || schedule.frequency.toLowerCase();
	return `${label} at ${formatTime(schedule.preferredTime)} (${schedule.timezone})`;
}

export function confidencePercent(confidence: number): number {
	return Math.round(confidence * 100);
}

export function groupRecommendations<T extends RecommendationStatusItem>(items: T[]) {
	return {
		pending: items.filter((item) => item.status === 'PENDING'),
		accepted: items.filter((item) => item.status === 'ACCEPTED'),
		dismissed: items.filter((item) => item.status === 'DISMISSED')
	};
}
