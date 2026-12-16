import type { Ref, SelectHTMLAttributes } from 'react';
import { cn } from '@/lib/utils';

/**
 * Props for the NativeSelect primitive.
 */
export interface NativeSelectProps extends SelectHTMLAttributes<HTMLSelectElement> {
  ref?: Ref<HTMLSelectElement>;
}

/**
 * Browser-native dropdown styled like Input. Used inside table rows and short forms where the
 * platform control is the most accessible and keyboard-friendly choice.
 */
export function NativeSelect({ className, ref, children, ...restProps }: NativeSelectProps) {
  return (
    <select
      ref={ref}
      className={cn(
        'flex h-9 w-full rounded-md border border-border-strong bg-surface px-2.5 py-1 text-sm text-foreground shadow-xs transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring disabled:cursor-not-allowed disabled:bg-surface-subtle disabled:opacity-60 aria-[invalid=true]:border-destructive',
        className,
      )}
      {...restProps}
    >
      {children}
    </select>
  );
}
