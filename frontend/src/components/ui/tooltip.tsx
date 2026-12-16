import * as TooltipPrimitive from '@radix-ui/react-tooltip';
import type { ComponentPropsWithoutRef, Ref } from 'react';
import { cn } from '@/lib/utils';

/**
 * Provider required once near the application root for Radix Tooltips.
 */
export const TooltipProvider = TooltipPrimitive.Provider;

/**
 * Root Radix Tooltip controller.
 */
export const Tooltip = TooltipPrimitive.Root;

/**
 * Trigger element for a Tooltip.
 */
export const TooltipTrigger = TooltipPrimitive.Trigger;

/**
 * Accessible floating Tooltip content box.
 */
export function TooltipContent({
  className,
  sideOffset = 6,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof TooltipPrimitive.Content> & {
  ref?: Ref<HTMLDivElement>;
}) {
  return (
    <TooltipPrimitive.Portal>
      <TooltipPrimitive.Content
        ref={ref}
        sideOffset={sideOffset}
        className={cn(
          'z-50 max-w-xs rounded-md border border-border bg-foreground px-2.5 py-1.5 text-xs text-surface shadow-sm',
          className,
        )}
        {...restProps}
      />
    </TooltipPrimitive.Portal>
  );
}
