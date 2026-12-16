import { zodResolver } from '@hookform/resolvers/zod';
import { useEffect, useMemo, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { z } from 'zod';
import { FormField } from '@/components/kit/FormField';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { Button } from '@/components/ui/button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { applyProblemFieldErrors } from '@/lib/problem';

const ROLE_FIELDS = new Set<string>(['name', 'description']);

/**
 * What the dialog is doing: a blank new role, a copy of an existing role, or a rename.
 */
export type RoleFormMode = 'create' | 'clone' | 'rename';

/**
 * Props for the role form dialog.
 */
export interface RoleFormDialogProps {
  open: boolean;
  mode: RoleFormMode;
  /** The role being cloned or renamed; null for a new role. */
  sourceRole: { name: string; description?: string | null } | null;
  onOpenChange: (nextOpen: boolean) => void;
  onSubmit: (values: { name: string; description: string }) => Promise<void>;
}

/**
 * Dialog to create, clone or rename a role (name and description). Server field errors land on
 * their fields and any other error (name taken, role limit, version conflict) in an alert.
 */
export function RoleFormDialog({
  open,
  mode,
  sourceRole,
  onOpenChange,
  onSubmit,
}: RoleFormDialogProps) {
  const { t: translate } = useTranslation();
  const [submitError, setSubmitError] = useState<unknown>(null);

  const roleSchema = useMemo(
    () =>
      z.object({
        name: z
          .string()
          .trim()
          .min(1, translate('roles.nameRequired'))
          .max(100, translate('roles.nameTooLong')),
        description: z.string().trim().max(500, translate('roles.descriptionTooLong')),
      }),
    [translate],
  );
  type RoleFormValues = z.infer<typeof roleSchema>;

  const initialValues: RoleFormValues = {
    name: mode === 'rename' ? (sourceRole?.name ?? '') : '',
    description: mode === 'rename' ? (sourceRole?.description ?? '') : '',
  };

  const {
    register,
    handleSubmit,
    setError,
    reset,
    formState: { errors, isSubmitting },
  } = useForm<RoleFormValues>({
    resolver: zodResolver(roleSchema),
    defaultValues: initialValues,
  });

  useEffect(() => {
    if (open) {
      reset(initialValues);
      setSubmitError(null);
    }
    // Only a new opening should reset the form, not every re-render of the parent.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, mode, sourceRole?.name]);

  async function submit(values: RoleFormValues): Promise<void> {
    setSubmitError(null);
    try {
      await onSubmit(values);
    } catch (error) {
      if (!applyProblemFieldErrors(error, setError, ROLE_FIELDS)) {
        setSubmitError(error);
      }
    }
  }

  const title =
    mode === 'create'
      ? translate('roles.createDialogTitle')
      : mode === 'clone'
        ? translate('roles.cloneDialogTitle', { name: sourceRole?.name ?? '' })
        : translate('roles.renameDialogTitle');
  const submitLabel =
    mode === 'create'
      ? translate('roles.createSubmit')
      : mode === 'clone'
        ? translate('roles.cloneSubmit')
        : translate('roles.renameSubmit');

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          <DialogDescription>
            {mode === 'clone' ? translate('roles.cloneHint') : translate('roles.subtitle')}
          </DialogDescription>
        </DialogHeader>
        <form onSubmit={handleSubmit(submit)} noValidate className="space-y-4">
          <ProblemAlert error={submitError} />
          <FormField label={translate('roles.roleNameLabel')} error={errors.name?.message} required>
            {(controlProps) => (
              <Input {...controlProps} {...register('name')} autoComplete="off" maxLength={100} />
            )}
          </FormField>
          <FormField
            label={translate('roles.roleDescriptionLabel')}
            error={errors.description?.message}
          >
            {(controlProps) => (
              <Input
                {...controlProps}
                {...register('description')}
                autoComplete="off"
                maxLength={500}
              />
            )}
          </FormField>
          <DialogFooter>
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
              {translate('common.cancel')}
            </Button>
            <Button type="submit" disabled={isSubmitting}>
              {isSubmitting ? translate('roles.saving') : submitLabel}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
