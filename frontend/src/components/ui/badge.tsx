import { cva, type VariantProps } from 'class-variance-authority';
import type { HTMLAttributes } from 'react';
import { cn } from '@/lib/utils';

/**
 * Styling variants for the Badge primitive.
 */
export const badgeVariants = cva(
  'inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-xs font-medium transition-colors',
  {
    variants: {
      variant: {
        default: 'border-transparent bg-primary-subtle text-primary-subtle-foreground',
        secondary: 'border-neutral-border bg-neutral-bg text-neutral-fg',
        success: 'border-success-border bg-success-bg text-success-fg',
        warning: 'border-warning-border bg-warning-bg text-warning-fg',
        destructive: 'border-destructive-border bg-destructive-bg text-destructive-fg',
        outline: 'border-border text-foreground',
      },
    },
    defaultVariants: {
      variant: 'default',
    },
  },
);

/**
 * Props for the Badge primitive.
 */
export interface BadgeProps
  extends HTMLAttributes<HTMLSpanElement>, VariantProps<typeof badgeVariants> {}

/**
 * Compact inline status or metadata badge.
 */
export function Badge({ className, variant, ...restProps }: BadgeProps) {
  return <span className={cn(badgeVariants({ variant }), className)} {...restProps} />;
}
