import { zodResolver } from '@hookform/resolvers/zod';
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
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
import type { BusinessResponseDTO } from '@/features/businesses/businesses-api';
import { useBusinessMutations } from '@/features/businesses/useBusinesses';
import { applyProblemFieldErrors } from '@/lib/problem';
import { toSafeHttpUrl } from '@/lib/safe-url';

const BUSINESS_FORM_FIELDS = new Set([
  'name',
  'website',
  'email',
  'phonePrimary',
  'phoneSecondary',
  'addressLine',
  'city',
  'state',
  'country',
  'industry',
  'services',
  'code',
  'externalRef',
]);

function createBusinessFormSchema(translate: (key: string) => string) {
  return z.object({
    name: z
      .string()
      .trim()
      .min(1, translate('businesses.validation.nameRequired'))
      .max(200, translate('businesses.validation.nameTooLong')),
    website: z
      .string()
      .trim()
      .max(500)
      .refine((value) => !value || toSafeHttpUrl(value) !== null, {
        message: translate('businesses.validation.invalidWebsite'),
      }),
    email: z
      .string()
      .trim()
      .max(254)
      .refine((value) => !value || z.string().email().safeParse(value).success, {
        message: translate('businesses.validation.invalidEmail'),
      }),
    phonePrimary: z.string().trim().max(40, translate('businesses.validation.phoneTooLong')),
    phoneSecondary: z.string().trim().max(40, translate('businesses.validation.phoneTooLong')),
    addressLine: z.string().trim().max(300),
    city: z.string().trim().max(120),
    state: z.string().trim().max(120),
    country: z.string().trim().max(120),
    industry: z.string().trim().max(120),
    services: z.string().trim().max(500),
    code: z.string().trim().max(80),
    externalRef: z.string().trim().max(80),
  });
}

type BusinessFormValues = z.infer<ReturnType<typeof createBusinessFormSchema>>;

/**
 * Props for BusinessFormDialog.
 */
export interface BusinessFormDialogProps {
  open: boolean;
  onOpenChange: (nextOpen: boolean) => void;
  existingBusiness?: BusinessResponseDTO | null;
  onSaved?: (savedBusiness: BusinessResponseDTO) => void;
}

/**
 * Accessible modal dialog for creating or editing a CRM business record.
 * Sends full editable fields plus optimistic version on PATCH and maps server errors inline.
 */
export function BusinessFormDialog({
  open,
  onOpenChange,
  existingBusiness = null,
  onSaved,
}: BusinessFormDialogProps) {
  const { t: translate } = useTranslation();
  const { create, update } = useBusinessMutations();
  const [serverError, setServerError] = useState<unknown>(null);

  const isEditing = Boolean(existingBusiness);
  const isPending = create.isPending || update.isPending;

  const form = useForm<BusinessFormValues>({
    resolver: zodResolver(createBusinessFormSchema(translate)),
    defaultValues: {
      name: '',
      website: '',
      email: '',
      phonePrimary: '',
      phoneSecondary: '',
      addressLine: '',
      city: '',
      state: '',
      country: '',
      industry: '',
      services: '',
      code: '',
      externalRef: '',
    },
  });

  // Clears the previous server error only when the dialog opens or closes. A refetch after a
  // version conflict replaces existingBusiness and must not wipe the conflict message.
  useEffect(() => {
    setServerError(null);
  }, [open]);

  useEffect(() => {
    if (!open) {
      return;
    }
    form.reset({
      name: existingBusiness?.name ?? '',
      website: existingBusiness?.website ?? '',
      email: existingBusiness?.email ?? '',
      phonePrimary: existingBusiness?.phonePrimary ?? '',
      phoneSecondary: existingBusiness?.phoneSecondary ?? '',
      addressLine: existingBusiness?.addressLine ?? '',
      city: existingBusiness?.city ?? '',
      state: existingBusiness?.state ?? '',
      country: existingBusiness?.country ?? '',
      industry: existingBusiness?.industry ?? '',
      services: existingBusiness?.services ?? '',
      code: existingBusiness?.code ?? '',
      externalRef: existingBusiness?.externalRef ?? '',
    });
  }, [open, existingBusiness, form]);

  async function handleBusinessSubmit(values: BusinessFormValues): Promise<void> {
    setServerError(null);
    const sharedPayload = {
      name: values.name.trim(),
      website: values.website.trim() || undefined,
      email: values.email.trim() || undefined,
      phonePrimary: values.phonePrimary.trim() || undefined,
      phoneSecondary: values.phoneSecondary.trim() || undefined,
      addressLine: values.addressLine.trim() || undefined,
      city: values.city.trim() || undefined,
      state: values.state.trim() || undefined,
      country: values.country.trim() || undefined,
      industry: values.industry.trim() || undefined,
      services: values.services.trim() || undefined,
      code: values.code.trim() || undefined,
      externalRef: values.externalRef.trim() || undefined,
    };

    try {
      const savedBusiness = existingBusiness
        ? await update.mutateAsync({
            businessId: existingBusiness.id,
            payload: { ...sharedPayload, version: existingBusiness.version },
          })
        : await create.mutateAsync(sharedPayload);

      showToast({
        title: translate(isEditing ? 'businesses.updatedToast' : 'businesses.createdToast'),
        variant: 'success',
      });
      onOpenChange(false);
      onSaved?.(savedBusiness);
    } catch (error) {
      setServerError(error);
      applyProblemFieldErrors(error, form.setError, BUSINESS_FORM_FIELDS);
    }
  }

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>
            {existingBusiness
              ? translate('businesses.form.editTitle', { name: existingBusiness.name })
              : translate('businesses.form.createTitle')}
          </DialogTitle>
        </DialogHeader>

        <form onSubmit={form.handleSubmit(handleBusinessSubmit)} noValidate className="space-y-4">
          {serverError ? <ProblemAlert error={serverError} /> : null}

          <div className="grid gap-4 sm:grid-cols-2">
            <FormField
              label={translate('businesses.form.nameLabel')}
              error={form.formState.errors.name?.message}
              required
              className="sm:col-span-2"
            >
              {(controlProps) => <Input {...controlProps} type="text" {...form.register('name')} />}
            </FormField>

            <FormField
              label={translate('businesses.form.websiteLabel')}
              error={form.formState.errors.website?.message}
            >
              {(controlProps) => (
                <Input
                  {...controlProps}
                  type="url"
                  placeholder="https://example.com"
                  {...form.register('website')}
                />
              )}
            </FormField>

            <FormField
              label={translate('businesses.form.emailLabel')}
              error={form.formState.errors.email?.message}
            >
              {(controlProps) => (
                <Input {...controlProps} type="email" {...form.register('email')} />
              )}
            </FormField>

            <FormField
              label={translate('businesses.form.phonePrimaryLabel')}
              error={form.formState.errors.phonePrimary?.message}
            >
              {(controlProps) => (
                <Input {...controlProps} type="tel" {...form.register('phonePrimary')} />
              )}
            </FormField>

            <FormField
              label={translate('businesses.form.phoneSecondaryLabel')}
              error={form.formState.errors.phoneSecondary?.message}
            >
              {(controlProps) => (
                <Input {...controlProps} type="tel" {...form.register('phoneSecondary')} />
              )}
            </FormField>

            <FormField
              label={translate('businesses.form.industryLabel')}
              error={form.formState.errors.industry?.message}
            >
              {(controlProps) => (
                <Input {...controlProps} type="text" {...form.register('industry')} />
              )}
            </FormField>

            <FormField
              label={translate('businesses.form.codeLabel')}
              error={form.formState.errors.code?.message}
            >
              {(controlProps) => <Input {...controlProps} type="text" {...form.register('code')} />}
            </FormField>

            <FormField
              label={translate('businesses.form.addressLineLabel')}
              error={form.formState.errors.addressLine?.message}
              className="sm:col-span-2"
            >
              {(controlProps) => (
                <Input {...controlProps} type="text" {...form.register('addressLine')} />
              )}
            </FormField>

            <FormField
              label={translate('businesses.form.cityLabel')}
              error={form.formState.errors.city?.message}
            >
              {(controlProps) => <Input {...controlProps} type="text" {...form.register('city')} />}
            </FormField>

            <FormField
              label={translate('businesses.form.stateLabel')}
              error={form.formState.errors.state?.message}
            >
              {(controlProps) => (
                <Input {...controlProps} type="text" {...form.register('state')} />
              )}
            </FormField>

            <FormField
              label={translate('businesses.form.countryLabel')}
              error={form.formState.errors.country?.message}
            >
              {(controlProps) => (
                <Input {...controlProps} type="text" {...form.register('country')} />
              )}
            </FormField>

            <FormField
              label={translate('businesses.form.externalRefLabel')}
              error={form.formState.errors.externalRef?.message}
            >
              {(controlProps) => (
                <Input {...controlProps} type="text" {...form.register('externalRef')} />
              )}
            </FormField>

            <FormField
              label={translate('businesses.form.servicesLabel')}
              error={form.formState.errors.services?.message}
              className="sm:col-span-2"
            >
              {(controlProps) => (
                <Input {...controlProps} type="text" {...form.register('services')} />
              )}
            </FormField>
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
                ? translate('businesses.form.saving')
                : isEditing
                  ? translate('businesses.form.saveSubmit')
                  : translate('businesses.form.createSubmit')}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
