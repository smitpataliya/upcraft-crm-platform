import { z } from 'zod';
import { CONTACT_TRAITS } from '@/features/contacts/contact-traits';
import { toSafeHttpUrl } from '@/lib/safe-url';

/**
 * Builds the Zod validation schema for the CRM contact create/edit form matching OpenAPI limits.
 */
export function createContactFormSchema(translate: (key: string) => string) {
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
      traits: z.array(z.enum(CONTACT_TRAITS)),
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

export type ContactFormValues = z.infer<ReturnType<typeof createContactFormSchema>>;
