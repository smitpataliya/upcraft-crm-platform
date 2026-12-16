import type { InputHTMLAttributes, Ref } from 'react';
import { cn } from '@/lib/utils';

/**
 * Props for the Input primitive.
 */
export interface InputProps extends InputHTMLAttributes<HTMLInputElement> {
  ref?: Ref<HTMLInputElement>;
}

/**
 * Single-line text input styled with design tokens and high-contrast focus rings.
 */
export function Input({ className, type = 'text', ref, ...restProps }: InputProps) {
  return (
    <input
      ref={ref}
      type={type}
      className={cn(
        'flex h-9 w-full rounded-md border border-border-strong bg-surface px-3 py-1 text-sm text-foreground shadow-xs transition-colors placeholder:text-subtle-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring disabled:cursor-not-allowed disabled:bg-surface-subtle disabled:opacity-60 aria-[invalid=true]:border-destructive',
        className,
      )}
      {...restProps}
    />
  );
}
