export type FlashKind = 'info' | 'success' | 'error';

export interface ToastMessage {
	id: number;
	message: string;
	kind: FlashKind;
}

class FlashState {
	toasts = $state<ToastMessage[]>([]);
	private nextId = 0;

	show(message: string, kind: FlashKind = 'success') {
		this.toasts.push({ id: ++this.nextId, message, kind });
	}

	clear(id?: number) {
		this.toasts = id === undefined ? [] : this.toasts.filter((toast) => toast.id !== id);
	}
}

export const flashState = new FlashState();
