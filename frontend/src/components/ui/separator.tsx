import * as SeparatorPrimitive from '@radix-ui/react-separator';
import type { ComponentPropsWithoutRef, Ref } from 'react';
import { cn } from '@/lib/utils';

/**
 * Semantic horizontal or vertical divider built on Radix Separator.
 */
export function Separator({
  className,
  orientation = 'horizontal',
  decorative = true,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof SeparatorPrimitive.Root> & {
  ref?: Ref<HTMLDivElement>;
}) {
  return (
    <SeparatorPrimitive.Root
      ref={ref}
      decorative={decorative}
      orientation={orientation}
      className={cn(
        'shrink-0 bg-border',
        orientation === 'horizontal' ? 'h-px w-full' : 'h-full w-px',
        className,
      )}
      {...restProps}
    />
  );
}
