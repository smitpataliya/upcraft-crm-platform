import * as DialogPrimitive from '@radix-ui/react-dialog';
import { X } from 'lucide-react';
import type { ComponentPropsWithoutRef, HTMLAttributes, Ref } from 'react';
import { useFocusReturn } from '@/lib/use-focus-return';
import { cn } from '@/lib/utils';

/**
 * Root Radix Dialog controller.
 */
export const Dialog = DialogPrimitive.Root;

/**
 * Trigger element that opens a Dialog.
 */
export const DialogTrigger = DialogPrimitive.Trigger;

/**
 * Portal wrapper for rendering Dialog overlays outside the main flow.
 */
export const DialogPortal = DialogPrimitive.Portal;

/**
 * Close trigger primitive inside a Dialog.
 */
export const DialogClose = DialogPrimitive.Close;

/**
 * Backdrop overlay behind an open Dialog.
 */
export function DialogOverlay({
  className,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof DialogPrimitive.Overlay> & {
  ref?: Ref<HTMLDivElement>;
}) {
  return (
    <DialogPrimitive.Overlay
      ref={ref}
      className={cn(
        'fixed inset-0 z-50 bg-foreground/40 backdrop-blur-[1px] transition-opacity',
        className,
      )}
      {...restProps}
    />
  );
}

/**
 * Accessible modal dialog panel that traps focus and restores it on close.
 */
export function DialogContent(
  props: ComponentPropsWithoutRef<typeof DialogPrimitive.Content> & {
    ref?: Ref<HTMLDivElement>;
  },
) {
  return (
    <DialogPortal>
      <DialogOverlay />
      <DialogPanel {...props} />
    </DialogPortal>
  );
}

// Mounts only while the dialog is open, so it can remember which control had focus at that moment.
function DialogPanel({
  className,
  children,
  ref,
  onCloseAutoFocus,
  ...restProps
}: ComponentPropsWithoutRef<typeof DialogPrimitive.Content> & {
  ref?: Ref<HTMLDivElement>;
}) {
  const returnFocus = useFocusReturn(onCloseAutoFocus);
  return (
    <DialogPrimitive.Content
      ref={ref}
      onCloseAutoFocus={returnFocus}
      className={cn(
        'fixed top-1/2 left-1/2 z-50 grid w-[calc(100%-2rem)] max-w-lg -translate-x-1/2 -translate-y-1/2 gap-4 rounded-lg border border-border bg-surface p-6 text-foreground shadow-md focus-visible:outline-none',
        className,
      )}
      {...restProps}
    >
      {children}
      <DialogPrimitive.Close
        aria-label="Close"
        className="absolute top-4 right-4 rounded-sm p-1 text-muted-foreground transition-colors hover:bg-surface-subtle hover:text-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring cursor-pointer"
      >
        <X className="h-4 w-4" aria-hidden="true" />
      </DialogPrimitive.Close>
    </DialogPrimitive.Content>
  );
}

/**
 * Left-anchored modal panel (navigation drawer) that traps focus, closes on Escape and
 * returns focus to the control that opened it. Callers supply their own close control.
 */
export function DrawerContent({
  className,
  overlayClassName,
  children,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof DialogPrimitive.Content> & {
  overlayClassName?: string;
  ref?: Ref<HTMLDivElement>;
}) {
  return (
    <DialogPortal>
      <DialogOverlay className={overlayClassName} />
      <DialogPrimitive.Content
        ref={ref}
        aria-describedby={undefined}
        className={cn(
          'fixed inset-y-0 left-0 z-50 flex w-[var(--sidebar-width)] max-w-[85vw] flex-col border-r border-border bg-surface text-foreground shadow-md focus-visible:outline-none',
          className,
        )}
        {...restProps}
      >
        {children}
      </DialogPrimitive.Content>
    </DialogPortal>
  );
}

/**
 * Header layout for a Dialog.
 */
export function DialogHeader({ className, ...restProps }: HTMLAttributes<HTMLDivElement>) {
  return <div className={cn('flex flex-col space-y-1.5 text-left', className)} {...restProps} />;
}

/**
 * Footer action row for a Dialog.
 */
export function DialogFooter({ className, ...restProps }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div
      className={cn('flex flex-col-reverse gap-2 sm:flex-row sm:justify-end', className)}
      {...restProps}
    />
  );
}

/**
 * Accessible Dialog title.
 */
export function DialogTitle({
  className,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof DialogPrimitive.Title> & {
  ref?: Ref<HTMLHeadingElement>;
}) {
  return (
    <DialogPrimitive.Title
      ref={ref}
      className={cn('text-base font-semibold leading-none tracking-tight', className)}
      {...restProps}
    />
  );
}

/**
 * Accessible Dialog description.
 */
export function DialogDescription({
  className,
  ref,
  ...restProps
}: ComponentPropsWithoutRef<typeof DialogPrimitive.Description> & {
  ref?: Ref<HTMLParagraphElement>;
}) {
  return (
    <DialogPrimitive.Description
      ref={ref}
      className={cn('text-sm text-muted-foreground', className)}
      {...restProps}
    />
  );
}
