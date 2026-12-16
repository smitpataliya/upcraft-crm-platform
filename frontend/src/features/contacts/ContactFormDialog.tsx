import { zodResolver } from '@hookform/resolvers/zod';
import { useEffect, useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { z } from 'zod';
import { FormField } from '@/components/kit/FormField';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { showToast } from '@/components/kit/toast-store';
import { Button } from '@/components/ui/button';
import {
  Dialog,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Switch } from '@/components/ui/switch';
import { BusinessPicker } from '@/features/businesses/BusinessPicker';
import { CONTACT_TRAITS, type ContactTrait } from '@/features/contacts/contact-traits';
import type { ContactResponseDTO } from '@/features/contacts/contacts-api';
import { useContactMutations } from '@/features/contacts/useContacts';
import { applyProblemFieldErrors } from '@/lib/problem';
import { toSafeHttpUrl } from '@/lib/safe-url';
import { cn } from '@/lib/utils';

const CONTACT_FORM_FIELDS = new Set([
  'businessId',
  'fullName',
  'title',
  'email',
  'phone',
  'linkedinUrl',
  'responsibility',
  'remarks',
  'workingHoursStart',
  'workingHoursEnd',
  'active',
  'emailUnsubscribed',
  'traits',
]);

function normalizeTimeForInput(value: string | null | undefined): string {
  if (!value) {
    return '';
  }
  return value.slice(0, 5);
}

function createContactFormSchema(translate: (key: string) => string) {
  return z
    .object({
      businessId: z.string().uuid(translate('contacts.validation.businessRequired')),
      fullName: z
        .string()
        .trim()
        .min(1, translate('contacts.validation.fullNameRequired'))
        .max(200),
      title: z.string().trim().min(1, translate('contacts.validation.titleRequired')).max(120),
      email: z
        .string()
        .trim()
        .max(254)
        .refine((value) => !value || z.string().email().safeParse(value).success, {
          message: translate('contacts.validation.invalidEmail'),
        }),
      phone: z.string().trim().max(40),
      linkedinUrl: z
        .string()
        .trim()
        .max(500)
        .refine((value) => !value || toSafeHttpUrl(value) !== null, {
          message: translate('contacts.validation.invalidLinkedinUrl'),
        }),
      responsibility: z
        .string()
        .trim()
        .min(1, translate('contacts.validation.responsibilityRequired'))
        .max(500),
      remarks: z.string().trim().max(2000),
      workingHoursStart: z.string().trim(),
      workingHoursEnd: z.string().trim(),
      active: z.boolean(),
      emailUnsubscribed: z.boolean(),
      traits: z.array(
        z.enum([
          'ANALYTICAL',
          'DECISIVE',
          'RELATIONSHIP_FOCUSED',
          'INNOVATIVE',
          'DETAIL_ORIENTED',
          'RESULTS_DRIVEN',
          'COLLABORATIVE',
          'RISK_TAKER',
        ]),
      ),
    })
    .superRefine((values, context) => {
      const hasStart = Boolean(values.workingHoursStart);
      const hasEnd = Boolean(values.workingHoursEnd);
      if (hasStart !== hasEnd) {
        context.addIssue({
          code: z.ZodIssueCode.custom,
          path: ['workingHoursEnd'],
          message: translate('contacts.validation.workingHoursPair'),
        });
      } else if (hasStart && hasEnd && values.workingHoursEnd <= values.workingHoursStart) {
        context.addIssue({
          code: z.ZodIssueCode.custom,
          path: ['workingHoursEnd'],
          message: translate('contacts.validation.workingHoursOrder'),
        });
      }
    });
}

type ContactFormValues = z.infer<ReturnType<typeof createContactFormSchema>>;

/**
 * Props for ContactFormDialog.
 */
export interface ContactFormDialogProps {
  open: boolean;
  onOpenChange: (nextOpen: boolean) => void;
  existingContact?: ContactResponseDTO | null;
  lockedBusinessId?: string;
  lockedBusinessName?: string;
  onSaved?: (savedContact: ContactResponseDTO) => void;
}

/**
 * Accessible modal dialog for creating or editing a CRM contact.
 * Enforces business selection on create (locked when editing per C-D5), working-hours pair/order,
 * http/https LinkedIn validation, and fixed personality traits.
 * On create without a locked business, the parent business is chosen with BusinessPicker, which
 * needs BUSINESSES read: callers must not offer "new contact" to users without it.
 */
export function ContactFormDialog({
  open,
  onOpenChange,
  existingContact = null,
  lockedBusinessId,
  lockedBusinessName,
  onSaved,
}: ContactFormDialogProps) {
  const { t: translate } = useTranslation();
  const { create, update } = useContactMutations();
  const [serverError, setServerError] = useState<unknown>(null);

  const isEditing = Boolean(existingContact);
  const isPending = create.isPending || update.isPending;

  const form = useForm<ContactFormValues>({
    resolver: zodResolver(createContactFormSchema(translate)),
    defaultValues: {
      businessId: lockedBusinessId ?? '',
      fullName: '',
      title: '',
      email: '',
      phone: '',
      linkedinUrl: '',
      responsibility: '',
      remarks: '',
      workingHoursStart: '',
      workingHoursEnd: '',
      active: true,
      emailUnsubscribed: false,
      traits: [],
    },
  });

  // Clears the previous server error only when the dialog opens or closes. A refetch after a
  // version conflict replaces existingContact and must not wipe the conflict message.
  useEffect(() => {
    setServerError(null);
  }, [open]);

  useEffect(() => {
    if (!open) {
      return;
    }
    const defaultBusinessId = existingContact?.businessId ?? lockedBusinessId ?? '';
    form.reset({
      businessId: defaultBusinessId,
      fullName: existingContact?.fullName ?? '',
      title: existingContact?.title ?? '',
      email: existingContact?.email ?? '',
      phone: existingContact?.phone ?? '',
      linkedinUrl: existingContact?.linkedinUrl ?? '',
      responsibility: existingContact?.responsibility ?? '',
      remarks: existingContact?.remarks ?? '',
      workingHoursStart: normalizeTimeForInput(existingContact?.workingHoursStart),
      workingHoursEnd: normalizeTimeForInput(existingContact?.workingHoursEnd),
      active: existingContact?.active ?? true,
      emailUnsubscribed: existingContact?.emailUnsubscribed ?? false,
      traits: existingContact?.traits ?? [],
    });
  }, [open, existingContact, lockedBusinessId, form]);

  async function handleContactSubmit(values: ContactFormValues): Promise<void> {
    setServerError(null);
    const sharedPayload = {
      fullName: values.fullName.trim(),
      title: values.title.trim(),
      email: values.email.trim() || undefined,
      phone: values.phone.trim() || undefined,
      linkedinUrl: values.linkedinUrl.trim() || undefined,
      responsibility: values.responsibility.trim(),
      remarks: values.remarks.trim() || undefined,
      workingHoursStart: values.workingHoursStart || undefined,
      workingHoursEnd: values.workingHoursEnd || undefined,
      active: values.active,
      emailUnsubscribed: values.emailUnsubscribed,
      traits: values.traits,
    };

    try {
      const savedContact = existingContact
        ? await update.mutateAsync({
            contactId: existingContact.id,
            businessId: existingContact.businessId,
            payload: { ...sharedPayload, version: existingContact.version },
          })
        : await create.mutateAsync({
            businessId: values.businessId,
            ...sharedPayload,
          });

      showToast({
        title: translate(isEditing ? 'contacts.updatedToast' : 'contacts.createdToast'),
        variant: 'success',
      });
      onOpenChange(false);
      onSaved?.(savedContact);
    } catch (error) {
      setServerError(error);
      applyProblemFieldErrors(error, form.setError, CONTACT_FORM_FIELDS);
    }
  }

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>
            {existingContact
              ? translate('contacts.form.editTitle', { name: existingContact.fullName })
              : translate('contacts.form.createTitle')}
          </DialogTitle>
        </DialogHeader>

        <form onSubmit={form.handleSubmit(handleContactSubmit)} noValidate className="space-y-4">
          {serverError ? <ProblemAlert error={serverError} /> : null}

          <div className="grid gap-4 sm:grid-cols-2">
            {isEditing || lockedBusinessId ? (
              <FormField label={translate('contacts.form.businessLabel')} className="sm:col-span-2">
                {(controlProps) => (
                  <Input
                    {...controlProps}
                    type="text"
                    readOnly
                    disabled
                    value={existingContact?.businessName ?? lockedBusinessName ?? ''}
                  />
                )}
              </FormField>
            ) : (
              <FormField
                label={translate('contacts.form.businessLabel')}
                error={form.formState.errors.businessId?.message}
                required
                className="sm:col-span-2"
              >
                {(controlProps) => (
                  <Controller
                    control={form.control}
                    name="businessId"
                    render={({ field }) => (
                      <BusinessPicker
                        id={controlProps.id}
                        aria-invalid={controlProps['aria-invalid']}
                        aria-describedby={controlProps['aria-describedby']}
                        value={field.value}
                        onChange={field.onChange}
                        activeOnly
                        emptyOptionLabel={translate('contacts.form.chooseBusiness')}
                      />
                    )}
                  />
                )}
              </FormField>
            )}

            <FormField
              label={translate('contacts.form.fullNameLabel')}
              error={form.formState.errors.fullName?.message}
              required
            >
              {(controlProps) => (
                <Input {...controlProps} type="text" {...form.register('fullName')} />
              )}
            </FormField>

            <FormField
              label={translate('contacts.form.titleLabel')}
              error={form.formState.errors.title?.message}
              required
            >
              {(controlProps) => (
                <Input {...controlProps} type="text" {...form.register('title')} />
              )}
            </FormField>

            <FormField
              label={translate('contacts.form.emailLabel')}
              error={form.formState.errors.email?.message}
            >
              {(controlProps) => (
                <Input {...controlProps} type="email" {...form.register('email')} />
              )}
            </FormField>

            <FormField
              label={translate('contacts.form.phoneLabel')}
              error={form.formState.errors.phone?.message}
            >
              {(controlProps) => <Input {...controlProps} type="tel" {...form.register('phone')} />}
            </FormField>

            <FormField
              label={translate('contacts.form.linkedinLabel')}
              error={form.formState.errors.linkedinUrl?.message}
              className="sm:col-span-2"
            >
              {(controlProps) => (
                <Input
                  {...controlProps}
                  type="url"
                  placeholder="https://www.linkedin.com/in/..."
                  {...form.register('linkedinUrl')}
                />
              )}
            </FormField>

            <FormField
              label={translate('contacts.form.responsibilityLabel')}
              error={form.formState.errors.responsibility?.message}
              required
              className="sm:col-span-2"
            >
              {(controlProps) => (
                <Input {...controlProps} type="text" {...form.register('responsibility')} />
              )}
            </FormField>

            <FormField
              label={translate('contacts.form.workingHoursStartLabel')}
              error={form.formState.errors.workingHoursStart?.message}
            >
              {(controlProps) => (
                <Input {...controlProps} type="time" {...form.register('workingHoursStart')} />
              )}
            </FormField>

            <FormField
              label={translate('contacts.form.workingHoursEndLabel')}
              error={form.formState.errors.workingHoursEnd?.message}
            >
              {(controlProps) => (
                <Input {...controlProps} type="time" {...form.register('workingHoursEnd')} />
              )}
            </FormField>

            <FormField
              label={translate('contacts.form.remarksLabel')}
              error={form.formState.errors.remarks?.message}
              className="sm:col-span-2"
            >
              {(controlProps) => (
                <Input {...controlProps} type="text" {...form.register('remarks')} />
              )}
            </FormField>

            <div className="space-y-2 sm:col-span-2">
              <Label>{translate('contacts.form.traitsLabel')}</Label>
              <Controller
                control={form.control}
                name="traits"
                render={({ field }) => (
                  <div
                    role="group"
                    aria-label={translate('contacts.form.traitsLabel')}
                    className="flex flex-wrap gap-1.5"
                  >
                    {CONTACT_TRAITS.map((trait: ContactTrait) => {
                      const isSelected = field.value.includes(trait);
                      return (
                        <button
                          key={trait}
                          type="button"
                          aria-pressed={isSelected}
                          onClick={() => {
                            const nextTraits = isSelected
                              ? field.value.filter((item) => item !== trait)
                              : [...field.value, trait];
                            field.onChange(nextTraits);
                          }}
                          className={cn(
                            'rounded-full border px-2.5 py-1 text-xs font-medium transition-colors cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring',
                            isSelected
                              ? 'border-primary bg-primary-subtle text-primary-subtle-foreground'
                              : 'border-border bg-surface text-muted-foreground hover:bg-surface-subtle hover:text-foreground',
                          )}
                        >
                          {translate(`contacts.traits.${trait}`)}
                        </button>
                      );
                    })}
                  </div>
                )}
              />
            </div>

            {isEditing ? (
              <div className="flex items-center justify-between rounded-md border border-border px-3 py-2">
                <Label htmlFor="contact-active-switch">
                  {translate('contacts.form.activeLabel')}
                </Label>
                <Controller
                  control={form.control}
                  name="active"
                  render={({ field }) => (
                    <Switch
                      id="contact-active-switch"
                      checked={field.value}
                      onCheckedChange={field.onChange}
                    />
                  )}
                />
              </div>
            ) : null}

            <div className="flex items-center justify-between rounded-md border border-border px-3 py-2">
              <Label htmlFor="contact-unsubscribed-switch">
                {translate('contacts.form.emailUnsubscribedLabel')}
              </Label>
              <Controller
                control={form.control}
                name="emailUnsubscribed"
                render={({ field }) => (
                  <Switch
                    id="contact-unsubscribed-switch"
                    checked={field.value}
                    onCheckedChange={field.onChange}
                  />
                )}
              />
            </div>
          </div>

          <DialogFooter>
            <Button
              type="button"
              variant="outline"
              disabled={isPending}
              onClick={() => onOpenChange(false)}
            >
              {translate('common.cancel')}
            </Button>
            <Button type="submit" disabled={isPending}>
              {isPending
                ? translate('contacts.form.saving')
                : isEditing
                  ? translate('contacts.form.saveSubmit')
                  : translate('contacts.form.createSubmit')}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
