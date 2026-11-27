const PASTELS = ['pink', 'mint', 'peach', 'sky', 'lemon'] as const;

export type Pastel = (typeof PASTELS)[number];

export function pastelFor(id: string): Pastel {
	let hash = 0x811c9dc5;
	for (let index = 0; index < id.length; index += 1) {
		hash ^= id.charCodeAt(index);
		hash = Math.imul(hash, 0x01000193);
	}

	return PASTELS[(hash >>> 0) % PASTELS.length];
}
