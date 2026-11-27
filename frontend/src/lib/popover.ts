interface PopoverOptions {
	open?: boolean;
	onClose?: () => void;
	trigger?: HTMLElement | null;
}

export function popover(node: HTMLElement, options: PopoverOptions = {}) {
	let current = options;

	function isOpen() {
		return node instanceof HTMLDetailsElement ? node.open : current.open === true;
	}

	function close() {
		if (node instanceof HTMLDetailsElement) node.open = false;
		else current.onClose?.();
	}

	function syncOpen() {
		if (isOpen()) node.dataset.open = 'true';
		else delete node.dataset.open;
	}

	function onPointerDown(event: PointerEvent) {
		if (!isOpen() || node.contains(event.target as Node)) return;
		close();
	}

	function onKeyDown(event: KeyboardEvent) {
		if (!isOpen() || event.key !== 'Escape') return;
		event.preventDefault();
		close();
		const trigger = current.trigger ?? (node instanceof HTMLDetailsElement ? node.querySelector('summary') : null);
		trigger?.focus();
	}

	document.addEventListener('pointerdown', onPointerDown);
	document.addEventListener('keydown', onKeyDown);
	node.addEventListener('toggle', syncOpen);
	syncOpen();

	return {
		update(next: PopoverOptions) {
			current = next;
			syncOpen();
		},
		destroy() {
			document.removeEventListener('pointerdown', onPointerDown);
			document.removeEventListener('keydown', onKeyDown);
			node.removeEventListener('toggle', syncOpen);
			delete node.dataset.open;
		}
	};
}
