import { AlertCircle } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { getProblemMessage, getProblemTraceId } from '@/lib/problem';
import { cn } from '@/lib/utils';

/**
 * Props for the ProblemAlert banner component.
 */
export interface ProblemAlertProps {
  error: unknown;
  overrideMessage?: string;
  className?: string;
}

/**
 * Accessible error alert rendering a translated RFC 9457 problem message and optional small traceId reference.
 */
export function ProblemAlert({ error, overrideMessage, className }: ProblemAlertProps) {
  const { t: translate } = useTranslation();
  if (!error && !overrideMessage) {
    return null;
  }

  const message = overrideMessage ?? getProblemMessage(error, translate);
  const traceId = error ? getProblemTraceId(error) : null;

  return (
    <div
      role="alert"
      aria-live="assertive"
      className={cn(
        'flex items-start gap-2.5 rounded-md border border-destructive-border bg-destructive-bg px-3.5 py-2.5 text-sm text-destructive-fg',
        className,
      )}
    >
      <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
      <div className="min-w-0 flex-1 space-y-1">
        <p className="leading-snug font-medium">{message}</p>
        {traceId ? (
          <p className="font-mono text-[11px] opacity-80">
            {translate('problem.traceIdLabel', { traceId })}
          </p>
        ) : null}
      </div>
    </div>
  );
}
