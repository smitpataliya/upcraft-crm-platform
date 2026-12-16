import type { ReactNode } from 'react';
import { useId } from 'react';
import { Label } from '@/components/ui/label';
import { cn } from '@/lib/utils';

/**
 * Props wired into the render-prop child of FormField for accessible label, hint, and error binding.
 */
export interface FormFieldControlProps {
  id: string;
  'aria-invalid': boolean;
  'aria-describedby': string | undefined;
}

/**
 * Props for the FormField wrapper component.
 */
export interface FormFieldProps {
  label: string;
  hint?: string;
  error?: string;
  required?: boolean;
  className?: string;
  children: (controlProps: FormFieldControlProps) => ReactNode;
}

/**
 * Accessible form field wrapper linking a Label, optional hint text, and inline error message
 * via generated IDs and aria-invalid / aria-describedby attributes.
 */
export function FormField({
  label,
  hint,
  error,
  required = false,
  className,
  children,
}: FormFieldProps) {
  const generatedFieldId = useId();
  const hintId = hint ? `${generatedFieldId}-hint` : undefined;
  const errorId = error ? `${generatedFieldId}-error` : undefined;
  const describedByIds = [hintId, errorId].filter(Boolean).join(' ') || undefined;

  return (
    <div className={cn('space-y-1.5', className)}>
      <Label htmlFor={generatedFieldId} className="flex items-center gap-1">
        <span>{label}</span>
        {required ? (
          <span aria-hidden="true" className="text-destructive">
            *
          </span>
        ) : null}
      </Label>
      {children({
        id: generatedFieldId,
        'aria-invalid': Boolean(error),
        'aria-describedby': describedByIds,
      })}
      {hint ? (
        <p id={hintId} className="text-xs text-muted-foreground">
          {hint}
        </p>
      ) : null}
      {error ? (
        <p id={errorId} role="alert" className="text-xs font-medium text-destructive">
          {error}
        </p>
      ) : null}
    </div>
  );
}
