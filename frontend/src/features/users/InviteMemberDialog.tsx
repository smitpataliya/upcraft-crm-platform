import { zodResolver } from '@hookform/resolvers/zod';
import { useMemo, useState } from 'react';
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
import { NativeSelect } from '@/components/ui/native-select';
import type { RoleSummaryResponseDTO } from '@/features/roles/roles-api';
import type {
  InviteMemberRequestDTO,
  MemberInvitationResponseDTO,
} from '@/features/users/users-api';
import { applyProblemFieldErrors } from '@/lib/problem';

const INVITE_FIELDS = new Set<string>(['email', 'fullName', 'roleId']);

/**
 * Props for the invite dialog.
 */
export interface InviteMemberDialogProps {
  open: boolean;
  onOpenChange: (nextOpen: boolean) => void;
  roles: RoleSummaryResponseDTO[];
  onInvite: (request: InviteMemberRequestDTO) => Promise<MemberInvitationResponseDTO>;
  onInvited: (result: MemberInvitationResponseDTO) => void;
}

/**
 * Dialog that invites a person by email: name, email and role. The server emails a single-use link;
 * the link is never shown here. Server field errors land on their fields, other errors in an alert.
 */
export function InviteMemberDialog({
  open,
  onOpenChange,
  roles,
  onInvite,
  onInvited,
}: InviteMemberDialogProps) {
  const { t: translate } = useTranslation();
  const [submitError, setSubmitError] = useState<unknown>(null);

  const inviteSchema = useMemo(
    () =>
      z.object({
        email: z
          .string()
          .trim()
          .min(1, translate('users.validation.emailRequired'))
          .max(254, translate('users.validation.emailTooLong'))
          .email(translate('users.validation.emailInvalid')),
        fullName: z
          .string()
          .trim()
          .min(1, translate('users.validation.nameRequired'))
          .max(150, translate('users.validation.nameTooLong')),
        roleId: z.string().min(1, translate('users.validation.roleRequired')),
      }),
    [translate],
  );
  type InviteFormValues = z.infer<typeof inviteSchema>;

  const {
    register,
    handleSubmit,
    setError,
    reset,
    formState: { errors, isSubmitting },
  } = useForm<InviteFormValues>({
    resolver: zodResolver(inviteSchema),
    defaultValues: { email: '', fullName: '', roleId: '' },
  });

  function handleOpenChange(nextOpen: boolean): void {
    if (!nextOpen) {
      reset();
      setSubmitError(null);
    }
    onOpenChange(nextOpen);
  }

  async function submit(values: InviteFormValues): Promise<void> {
    setSubmitError(null);
    try {
      const result = await onInvite({
        email: values.email,
        fullName: values.fullName,
        roleId: values.roleId,
      });
      reset();
      onInvited(result);
    } catch (error) {
      const appliedToFields = applyProblemFieldErrors(error, setError, INVITE_FIELDS);
      if (!appliedToFields) {
        setSubmitError(error);
      }
    }
  }

  return (
    <Dialog open={open} onOpenChange={handleOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{translate('users.inviteDialogTitle')}</DialogTitle>
          <DialogDescription>{translate('users.inviteDialogDescription')}</DialogDescription>
        </DialogHeader>
        <form onSubmit={handleSubmit(submit)} noValidate className="space-y-4">
          <ProblemAlert error={submitError} />
          <FormField label={translate('users.emailLabel')} error={errors.email?.message} required>
            {(controlProps) => (
              <Input
                {...controlProps}
                {...register('email')}
                type="email"
                autoComplete="off"
                maxLength={254}
              />
            )}
          </FormField>
          <FormField
            label={translate('users.inviteFullNameLabel')}
            error={errors.fullName?.message}
            required
          >
            {(controlProps) => (
              <Input
                {...controlProps}
                {...register('fullName')}
                autoComplete="off"
                maxLength={150}
              />
            )}
          </FormField>
          <FormField
            label={translate('users.inviteRoleLabel')}
            error={errors.roleId?.message}
            required
          >
            {(controlProps) => (
              <NativeSelect {...controlProps} {...register('roleId')}>
                <option value="">{translate('users.chooseRole')}</option>
                {roles.map((role) => (
                  <option key={role.id} value={role.id}>
                    {role.name}
                  </option>
                ))}
              </NativeSelect>
            )}
          </FormField>
          <DialogFooter>
            <Button type="button" variant="outline" onClick={() => handleOpenChange(false)}>
              {translate('common.cancel')}
            </Button>
            <Button type="submit" disabled={isSubmitting}>
              {isSubmitting ? translate('users.inviting') : translate('users.inviteSubmit')}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
