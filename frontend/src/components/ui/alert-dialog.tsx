import * as AlertDialogPrimitive from '@radix-ui/react-alert-dialog';
import type { ComponentPropsWithoutRef, HTMLAttributes, Ref } from 'react';
import { buttonVariants } from '@/components/ui/button';
import { useFocusReturn } from '@/lib/use-focus-return';
import { cn } from '@/lib/utils';

/**
 * Root Radix AlertDialog controller for confirmations requiring explicit action.
 */
export const AlertDialog = AlertDialogPrimitive.Root;

/**
 * Trigger element that opens an AlertDialog.
 */
export const AlertDialogTrigger = AlertDialogPrimitive.Trigger;

/**
 * Portal wrapper for AlertDialog overlays.
 */
export const AlertDialogPortal = AlertDialogPrimitive.Portal;

/**
 * Backdrop overlay behind an open AlertDialog.
 */
export function AlertDialogOverlay({
  className,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof AlertDialogPrimitive.Overlay> & {
  ref?: Ref<HTMLDivElement>;
}) {
  return (
    <AlertDialogPrimitive.Overlay
      ref={ref}
      className={cn('fixed inset-0 z-50 bg-foreground/40 backdrop-blur-[1px]', className)}
      {...restProps}
    />
  );
}

/**
 * Accessible confirmation modal panel with focus trapping and restore-on-close.
 */
export function AlertDialogContent(
  props: ComponentPropsWithoutRef<typeof AlertDialogPrimitive.Content> & {
    ref?: Ref<HTMLDivElement>;
  },
) {
  return (
    <AlertDialogPortal>
      <AlertDialogOverlay />
      <AlertDialogPanel {...props} />
    </AlertDialogPortal>
  );
}

// Mounts only while the dialog is open, so it can remember which control had focus at that moment.
function AlertDialogPanel({
  className,
  ref,
  onCloseAutoFocus,
  ...restProps
}: ComponentPropsWithoutRef<typeof AlertDialogPrimitive.Content> & {
  ref?: Ref<HTMLDivElement>;
}) {
  const returnFocus = useFocusReturn(onCloseAutoFocus);
  return (
    <AlertDialogPrimitive.Content
      ref={ref}
      onCloseAutoFocus={returnFocus}
      className={cn(
        'fixed top-1/2 left-1/2 z-50 grid w-[calc(100%-2rem)] max-w-md -translate-x-1/2 -translate-y-1/2 gap-4 rounded-lg border border-border bg-surface p-6 text-foreground shadow-md focus-visible:outline-none',
        className,
      )}
      {...restProps}
    />
  );
}

/**
 * Header layout for an AlertDialog.
 */
export function AlertDialogHeader({ className, ...restProps }: HTMLAttributes<HTMLDivElement>) {
  return <div className={cn('flex flex-col space-y-2 text-left', className)} {...restProps} />;
}

/**
 * Footer action row for an AlertDialog.
 */
export function AlertDialogFooter({ className, ...restProps }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div
      className={cn('flex flex-col-reverse gap-2 sm:flex-row sm:justify-end', className)}
      {...restProps}
    />
  );
}

/**
 * Accessible AlertDialog title.
 */
export function AlertDialogTitle({
  className,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof AlertDialogPrimitive.Title> & {
  ref?: Ref<HTMLHeadingElement>;
}) {
  return (
    <AlertDialogPrimitive.Title
      ref={ref}
      className={cn('text-base font-semibold leading-tight', className)}
      {...restProps}
    />
  );
}

/**
 * Accessible AlertDialog description.
 */
export function AlertDialogDescription({
  className,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof AlertDialogPrimitive.Description> & {
  ref?: Ref<HTMLParagraphElement>;
}) {
  return (
    <AlertDialogPrimitive.Description
      ref={ref}
      className={cn('text-sm text-muted-foreground', className)}
      {...restProps}
    />
  );
}

/**
 * Confirm action button inside an AlertDialog.
 */
export function AlertDialogAction({
  className,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof AlertDialogPrimitive.Action> & {
  ref?: Ref<HTMLButtonElement>;
}) {
  return (
    <AlertDialogPrimitive.Action
      ref={ref}
      className={cn(buttonVariants(), className)}
      {...restProps}
    />
  );
}

/**
 * Cancel button inside an AlertDialog.
 */
export function AlertDialogCancel({
  className,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof AlertDialogPrimitive.Cancel> & {
  ref?: Ref<HTMLButtonElement>;
}) {
  return (
    <AlertDialogPrimitive.Cancel
      ref={ref}
      className={cn(buttonVariants({ variant: 'outline' }), className)}
      {...restProps}
    />
  );
}
