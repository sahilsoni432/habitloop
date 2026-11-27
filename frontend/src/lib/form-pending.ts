export function markSubmitPending(
	form: HTMLFormElement,
	submitter: HTMLElement | null
): () => void {
	const button =
		submitter instanceof HTMLButtonElement
			? submitter
			: form.querySelector<HTMLButtonElement>('button[type="submit"]');
	if (!button || button.disabled) return () => {};

	const wasDisabled = button.disabled;
	button.setAttribute('aria-busy', 'true');
	button.disabled = true;
	let restored = false;

	return () => {
		if (restored) return;
		restored = true;
		button.removeAttribute('aria-busy');
		button.disabled = wasDisabled;
	};
}
