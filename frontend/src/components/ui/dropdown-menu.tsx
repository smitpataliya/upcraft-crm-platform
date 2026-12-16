import * as DropdownMenuPrimitive from '@radix-ui/react-dropdown-menu';
import { Check } from 'lucide-react';
import type { ComponentPropsWithoutRef, Ref } from 'react';
import { cn } from '@/lib/utils';

/**
 * Root Radix DropdownMenu controller.
 */
export const DropdownMenu = DropdownMenuPrimitive.Root;

/**
 * Trigger element that opens a DropdownMenu.
 */
export const DropdownMenuTrigger = DropdownMenuPrimitive.Trigger;

/**
 * Grouping wrapper inside a DropdownMenu.
 */
export const DropdownMenuGroup = DropdownMenuPrimitive.Group;

/**
 * Accessible floating menu content panel.
 */
export function DropdownMenuContent({
  className,
  sideOffset = 4,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof DropdownMenuPrimitive.Content> & {
  ref?: Ref<HTMLDivElement>;
}) {
  return (
    <DropdownMenuPrimitive.Portal>
      <DropdownMenuPrimitive.Content
        ref={ref}
        sideOffset={sideOffset}
        className={cn(
          'z-50 min-w-[11rem] overflow-hidden rounded-md border border-border bg-surface p-1 text-foreground shadow-md',
          className,
        )}
        {...restProps}
      />
    </DropdownMenuPrimitive.Portal>
  );
}

/**
 * Standard interactive menu item inside a DropdownMenu.
 */
export function DropdownMenuItem({
  className,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof DropdownMenuPrimitive.Item> & {
  ref?: Ref<HTMLDivElement>;
}) {
  return (
    <DropdownMenuPrimitive.Item
      ref={ref}
      className={cn(
        'relative flex cursor-pointer items-center gap-2 rounded-sm px-2.5 py-1.5 text-sm outline-none select-none transition-colors focus:bg-surface-subtle focus:text-foreground data-[disabled]:pointer-events-none data-[disabled]:opacity-50',
        className,
      )}
      {...restProps}
    />
  );
}

/**
 * Toggleable checkbox item inside a DropdownMenu (used for column visibility).
 */
export function DropdownMenuCheckboxItem({
  className,
  children,
  checked,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof DropdownMenuPrimitive.CheckboxItem> & {
  ref?: Ref<HTMLDivElement>;
}) {
  return (
    <DropdownMenuPrimitive.CheckboxItem
      ref={ref}
      checked={checked}
      className={cn(
        'relative flex cursor-pointer items-center rounded-sm py-1.5 pr-2.5 pl-8 text-sm outline-none select-none transition-colors focus:bg-surface-subtle data-[disabled]:pointer-events-none data-[disabled]:opacity-50',
        className,
      )}
      {...restProps}
    >
      <span className="absolute left-2 flex h-3.5 w-3.5 items-center justify-center">
        <DropdownMenuPrimitive.ItemIndicator>
          <Check className="h-3.5 w-3.5" aria-hidden="true" />
        </DropdownMenuPrimitive.ItemIndicator>
      </span>
      {children}
    </DropdownMenuPrimitive.CheckboxItem>
  );
}

/**
 * Non-interactive section label inside a DropdownMenu.
 */
export function DropdownMenuLabel({
  className,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof DropdownMenuPrimitive.Label> & {
  ref?: Ref<HTMLDivElement>;
}) {
  return (
    <DropdownMenuPrimitive.Label
      ref={ref}
      className={cn('px-2.5 py-1.5 text-xs font-semibold text-muted-foreground', className)}
      {...restProps}
    />
  );
}

/**
 * Visual divider inside a DropdownMenu.
 */
export function DropdownMenuSeparator({
  className,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof DropdownMenuPrimitive.Separator> & {
  ref?: Ref<HTMLDivElement>;
}) {
  return (
    <DropdownMenuPrimitive.Separator
      ref={ref}
      className={cn('-mx-1 my-1 h-px bg-border', className)}
      {...restProps}
    />
  );
}
