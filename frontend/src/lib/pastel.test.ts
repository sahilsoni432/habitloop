import { describe, expect, it } from 'vitest';
import { pastelFor } from './pastel';

describe('pastelFor', () => {
	it('assigns a stable pastel from the supported palette', () => {
		expect(pastelFor('user-123')).toBe('sky');
		expect(['pink', 'mint', 'peach', 'sky', 'lemon']).toContain(pastelFor('user-123'));
	});

	it('uses the full identifier to derive its pastel', () => {
		expect(pastelFor('habit-a')).toBe('mint');
		expect(pastelFor('habit-b')).toBe('pink');
	});
});
