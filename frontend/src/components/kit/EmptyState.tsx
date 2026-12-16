import type { ComponentType, ReactNode } from 'react';
import { cn } from '@/lib/utils';

/**
 * Props for the EmptyState component.
 */
export interface EmptyStateProps {
  icon: ComponentType<{ className?: string; 'aria-hidden'?: boolean }>;
  title: string;
  description: string;
  action?: ReactNode;
  className?: string;
}

/**
 * Consistent empty-state panel with an icon, clear title, guidance copy, and optional primary action.
 */
export function EmptyState({
  icon: IconComponent,
  title,
  description,
  action,
  className,
}: EmptyStateProps) {
  return (
    <div
      className={cn(
        'flex flex-col items-center justify-center rounded-lg border border-dashed border-border-strong bg-surface px-6 py-12 text-center',
        className,
      )}
    >
      <div className="flex h-11 w-11 items-center justify-center rounded-full bg-surface-subtle text-muted-foreground">
        <IconComponent className="h-5 w-5" aria-hidden={true} />
      </div>
      <h2 className="mt-4 text-base font-semibold text-foreground">{title}</h2>
      <p className="mt-1 max-w-md text-sm text-muted-foreground">{description}</p>
      {action ? <div className="mt-5">{action}</div> : null}
    </div>
  );
}
