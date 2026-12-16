import { AlertCircle, AlertTriangle, CheckCircle2, Info, X } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useToastStore, type ToastVariant } from '@/components/kit/toast-store';
import { cn } from '@/lib/utils';

const VARIANT_CLASSES: Record<ToastVariant, string> = {
  default: 'border-border bg-surface text-foreground',
  success: 'border-success-border bg-success-bg text-success-fg',
  warning: 'border-warning-border bg-warning-bg text-warning-fg',
  destructive: 'border-destructive-border bg-destructive-bg text-destructive-fg',
};

/**
 * Renders the icon corresponding to a toast variant (paired with text so colour is never the only signal).
 */
function ToastIcon({ variant }: { variant: ToastVariant }) {
  switch (variant) {
    case 'success':
      return <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />;
    case 'warning':
      return <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />;
    case 'destructive':
      return <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />;
    default:
      return <Info className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />;
  }
}

/**
 * Accessible live-region viewport displaying active toast notifications.
 */
export function ToastViewport() {
  const { t: translate } = useTranslation();
  const toasts = useToastStore((state) => state.toasts);
  const dismissToast = useToastStore((state) => state.dismissToast);

  return (
    <div
      role="region"
      aria-label="Notifications"
      className="pointer-events-none fixed right-4 bottom-4 z-50 flex w-full max-w-sm flex-col gap-2"
    >
      {toasts.map((toast) => {
        const isAssertive = toast.variant === 'destructive';
        return (
          <div
            key={toast.id}
            role={isAssertive ? 'alert' : 'status'}
            aria-live={isAssertive ? 'assertive' : 'polite'}
            className={cn(
              'pointer-events-auto flex items-start gap-3 rounded-lg border px-4 py-3 shadow-md',
              VARIANT_CLASSES[toast.variant],
            )}
          >
            <ToastIcon variant={toast.variant} />
            <div className="min-w-0 flex-1 space-y-1">
              <p className="text-sm font-medium leading-snug">{toast.title}</p>
              {toast.description ? (
                <p className="text-xs leading-relaxed opacity-90">{toast.description}</p>
              ) : null}
              {toast.traceId ? (
                <p className="font-mono text-[11px] opacity-75">
                  {translate('problem.traceIdLabel', { traceId: toast.traceId })}
                </p>
              ) : null}
            </div>
            <button
              type="button"
              onClick={() => dismissToast(toast.id)}
              aria-label={translate('common.dismissNotification')}
              className="rounded-sm p-1 opacity-70 transition-opacity hover:opacity-100 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring cursor-pointer"
            >
              <X className="h-3.5 w-3.5" aria-hidden="true" />
            </button>
          </div>
        );
      })}
    </div>
  );
}
