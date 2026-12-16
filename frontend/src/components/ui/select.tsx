import * as SelectPrimitive from '@radix-ui/react-select';
import { Check, ChevronDown } from 'lucide-react';
import type { ComponentPropsWithoutRef, Ref } from 'react';
import { cn } from '@/lib/utils';

/**
 * Root Radix Select controller.
 */
export const Select = SelectPrimitive.Root;

/**
 * Grouping wrapper for Select items.
 */
export const SelectGroup = SelectPrimitive.Group;

/**
 * Displays the currently selected value inside a SelectTrigger.
 */
export const SelectValue = SelectPrimitive.Value;

/**
 * Accessible Select trigger button.
 */
export function SelectTrigger({
  className,
  children,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof SelectPrimitive.Trigger> & {
  ref?: Ref<HTMLButtonElement>;
}) {
  return (
    <SelectPrimitive.Trigger
      ref={ref}
      className={cn(
        'flex h-9 w-full items-center justify-between gap-2 rounded-md border border-border-strong bg-surface px-3 py-1.5 text-sm text-foreground shadow-xs transition-colors cursor-pointer placeholder:text-subtle-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring disabled:cursor-not-allowed disabled:bg-surface-subtle disabled:opacity-60 [&>span]:line-clamp-1',
        className,
      )}
      {...restProps}
    >
      {children}
      <SelectPrimitive.Icon asChild>
        <ChevronDown className="h-4 w-4 shrink-0 text-muted-foreground" aria-hidden="true" />
      </SelectPrimitive.Icon>
    </SelectPrimitive.Trigger>
  );
}

/**
 * Dropdown list container for Select items.
 */
export function SelectContent({
  className,
  children,
  position = 'popper',
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof SelectPrimitive.Content> & {
  ref?: Ref<HTMLDivElement>;
}) {
  return (
    <SelectPrimitive.Portal>
      <SelectPrimitive.Content
        ref={ref}
        position={position}
        className={cn(
          'relative z-50 max-h-72 min-w-[8rem] overflow-hidden rounded-md border border-border bg-surface text-foreground shadow-md',
          position === 'popper' && 'translate-y-1',
          className,
        )}
        {...restProps}
      >
        <SelectPrimitive.Viewport
          className={cn(
            'p-1',
            position === 'popper' &&
              'h-[var(--radix-select-trigger-height)] w-full min-w-[var(--radix-select-trigger-width)]',
          )}
        >
          {children}
        </SelectPrimitive.Viewport>
      </SelectPrimitive.Content>
    </SelectPrimitive.Portal>
  );
}

/**
 * Individual selectable option inside a SelectContent list.
 */
export function SelectItem({
  className,
  children,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof SelectPrimitive.Item> & {
  ref?: Ref<HTMLDivElement>;
}) {
  return (
    <SelectPrimitive.Item
      ref={ref}
      className={cn(
        'relative flex w-full cursor-pointer select-none items-center rounded-sm py-1.5 pr-3 pl-8 text-sm outline-none focus:bg-surface-subtle focus:text-foreground data-[disabled]:pointer-events-none data-[disabled]:opacity-50',
        className,
      )}
      {...restProps}
    >
      <span className="absolute left-2 flex h-3.5 w-3.5 items-center justify-center">
        <SelectPrimitive.ItemIndicator>
          <Check className="h-3.5 w-3.5" aria-hidden="true" />
        </SelectPrimitive.ItemIndicator>
      </span>
      <SelectPrimitive.ItemText>{children}</SelectPrimitive.ItemText>
    </SelectPrimitive.Item>
  );
}
