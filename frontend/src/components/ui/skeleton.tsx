import type { HTMLAttributes } from 'react';
import { cn } from '@/lib/utils';

/**
 * Loading placeholder skeleton matching target layout dimensions.
 */
export function Skeleton({ className, ...restProps }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div
      aria-hidden="true"
      className={cn('animate-pulse rounded-md bg-surface-subtle', className)}
      {...restProps}
    />
  );
}
