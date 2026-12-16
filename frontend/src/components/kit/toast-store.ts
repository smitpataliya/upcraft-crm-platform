import { create } from 'zustand';
import { createRandomId } from '@/lib/random-id';

const DEFAULT_TOAST_DURATION_MS = 5000;

/**
 * Visual variant for an in-app toast notification.
 */
export type ToastVariant = 'default' | 'success' | 'warning' | 'destructive';

/**
 * Payload accepted when displaying a new toast notification.
 */
export interface ToastInput {
  title: string;
  description?: string;
  variant?: ToastVariant;
  traceId?: string | null;
  durationMs?: number;
}

/**
 * Stored toast record including generated identifier.
 */
export interface ToastRecord extends ToastInput {
  id: string;
  variant: ToastVariant;
}

interface ToastStoreState {
  toasts: ToastRecord[];
  showToast: (input: ToastInput) => string;
  dismissToast: (toastId: string) => void;
  clearToasts: () => void;
}

const activeToastTimers = new Map<string, ReturnType<typeof setTimeout>>();

/**
 * Zustand store managing transient toast notifications (client UI state only).
 */
export const useToastStore = create<ToastStoreState>((setState, getState) => ({
  toasts: [],

  showToast: (input: ToastInput): string => {
    const toastId = createRandomId();
    const durationMs = input.durationMs ?? DEFAULT_TOAST_DURATION_MS;
    const nextToast: ToastRecord = {
      ...input,
      id: toastId,
      variant: input.variant ?? 'default',
    };

    setState((previousState) => ({
      toasts: [...previousState.toasts, nextToast],
    }));

    if (durationMs > 0) {
      const timerHandle = setTimeout(() => {
        activeToastTimers.delete(toastId);
        getState().dismissToast(toastId);
      }, durationMs);
      activeToastTimers.set(toastId, timerHandle);
    }

    return toastId;
  },

  dismissToast: (toastId: string): void => {
    const existingTimer = activeToastTimers.get(toastId);
    if (existingTimer) {
      clearTimeout(existingTimer);
      activeToastTimers.delete(toastId);
    }
    setState((previousState) => ({
      toasts: previousState.toasts.filter((toast) => toast.id !== toastId),
    }));
  },

  clearToasts: (): void => {
    for (const timerHandle of activeToastTimers.values()) {
      clearTimeout(timerHandle);
    }
    activeToastTimers.clear();
    setState({ toasts: [] });
  },
}));

/**
 * Convenience helper for triggering a toast notification outside React components.
 */
export function showToast(input: ToastInput): string {
  return useToastStore.getState().showToast(input);
}
