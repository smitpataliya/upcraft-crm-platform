import * as LabelPrimitive from '@radix-ui/react-label';
import type { ComponentPropsWithoutRef, Ref } from 'react';
import { cn } from '@/lib/utils';

/**
 * Props for the Label primitive.
 */
export interface LabelProps extends ComponentPropsWithoutRef<typeof LabelPrimitive.Root> {
  ref?: Ref<HTMLLabelElement>;
}

/**
 * Accessible form field label built on Radix Label.
 */
export function Label({ className, ref, ...restProps }: LabelProps) {
  return (
    <LabelPrimitive.Root
      ref={ref}
      className={cn(
        'text-sm font-medium leading-none text-foreground peer-disabled:cursor-not-allowed peer-disabled:opacity-70',
        className,
      )}
      {...restProps}
    />
  );
}
