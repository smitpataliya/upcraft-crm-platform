import { z } from 'zod';
import { toSafeHttpUrl } from '@/lib/safe-url';

/**
 * Builds the Zod validation schema for the CRM business create/edit form matching OpenAPI limits.
 */
export function createBusinessFormSchema(translate: (key: string) => string) {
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
    city: z.string().trim().max(100),
    state: z.string().trim().max(100),
    country: z.string().trim().max(100),
    industry: z.string().trim().max(120),
    services: z.string().trim().max(500),
    code: z.string().trim().max(60),
    externalRef: z.string().trim().max(120),
  });
}

export type BusinessFormValues = z.infer<ReturnType<typeof createBusinessFormSchema>>;
