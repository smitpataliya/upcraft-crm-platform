import type { HTMLAttributes } from 'react';
import { cn } from '@/lib/utils';

/**
 * Surface card container with subtle border and elevation.
 */
export function Card({ className, ...restProps }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div
      className={cn(
        'rounded-lg border border-border bg-surface text-foreground shadow-xs',
        className,
      )}
      {...restProps}
    />
  );
}

/**
 * Top section of a Card containing title and description.
 */
export function CardHeader({ className, ...restProps }: HTMLAttributes<HTMLDivElement>) {
  return <div className={cn('flex flex-col space-y-1.5 p-6', className)} {...restProps} />;
}

/**
 * Semantic heading for a Card header.
 */
export function CardTitle({
  className,
  children,
  ...restProps
}: HTMLAttributes<HTMLHeadingElement>) {
  return (
    <h2
      className={cn(
        'text-lg font-semibold leading-tight tracking-tight text-foreground',
        className,
      )}
      {...restProps}
    >
      {children}
    </h2>
  );
}

/**
 * Supporting description text inside a Card header.
 */
export function CardDescription({ className, ...restProps }: HTMLAttributes<HTMLParagraphElement>) {
  return <p className={cn('text-sm text-muted-foreground', className)} {...restProps} />;
}

/**
 * Main body area of a Card.
 */
export function CardContent({ className, ...restProps }: HTMLAttributes<HTMLDivElement>) {
  return <div className={cn('p-6 pt-0', className)} {...restProps} />;
}

/**
 * Footer action bar for a Card.
 */
export function CardFooter({ className, ...restProps }: HTMLAttributes<HTMLDivElement>) {
  return <div className={cn('flex items-center p-6 pt-0', className)} {...restProps} />;
}
