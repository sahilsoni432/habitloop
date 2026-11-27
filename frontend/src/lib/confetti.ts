const colors = ['#ff7a59', '#ff6fb5', '#86e3bd', '#94cdff', '#ffe27a'];

export function confettiBurst(): void {
	if (window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return;

	const burst = document.createElement('span');
	burst.setAttribute('aria-hidden', 'true');
	burst.style.position = 'fixed';
	burst.style.zIndex = '1000';
	burst.style.left = '50%';
	burst.style.top = '42%';
	burst.style.pointerEvents = 'none';

	for (let index = 0; index < 24; index += 1) {
		const piece = document.createElement('i');
		const angle = (Math.PI * 2 * index) / 24;
		const distance = 55 + Math.random() * 95;
		piece.style.position = 'absolute';
		piece.style.width = `${5 + Math.random() * 5}px`;
		piece.style.height = `${7 + Math.random() * 6}px`;
		piece.style.borderRadius = '2px';
		piece.style.backgroundColor = colors[index % colors.length];
		piece.style.opacity = '1';
		piece.style.transition = 'transform 850ms cubic-bezier(.15,.7,.25,1), opacity 850ms ease';
		burst.append(piece);

		requestAnimationFrame(() => {
			piece.style.transform = `translate(${Math.cos(angle) * distance}px, ${Math.sin(angle) * distance}px) rotate(${Math.random() * 540}deg)`;
			piece.style.opacity = '0';
		});
	}

	document.body.append(burst);
	window.setTimeout(() => burst.remove(), 900);
}
