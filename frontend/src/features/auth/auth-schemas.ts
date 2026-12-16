import { z } from 'zod';

/**
 * Runtime Zod schema validating TenantSummaryResponseDTO payloads.
 */
export const tenantSummarySchema = z.object({
  id: z.string().uuid(),
  name: z.string(),
});

/**
 * Runtime Zod schema validating AuthSessionResponseDTO payloads from login, refresh, and select-tenant.
 */
export const authSessionResponseSchema = z.object({
  accessToken: z.string().min(1),
  tokenType: z.string(),
  expiresInSeconds: z.number(),
  tenant: tenantSummarySchema.nullable().optional(),
  tenants: z.array(tenantSummarySchema),
  tenantSelectionRequired: z.boolean(),
});

/**
 * Sign-in form validation schema.
 */
export const loginFormSchema = z.object({
  email: z
    .string()
    .trim()
    .min(1, 'Email is required')
    .max(320, 'Email is too long')
    .email('Enter a valid email address'),
  password: z
    .string()
    .min(1, 'Password is required')
    .max(128, 'Password must be 128 characters or fewer'),
});

/**
 * Type for validated sign-in form values.
 */
export type LoginFormValues = z.infer<typeof loginFormSchema>;

/**
 * Accept-invitation password setup validation schema (12 to 128 characters).
 */
export const acceptInvitationFormSchema = z
  .object({
    password: z
      .string()
      .min(12, 'Password must be at least 12 characters')
      .max(128, 'Password must be 128 characters or fewer'),
    confirmPassword: z.string().min(1, 'Confirm your password'),
  })
  .refine((values) => values.password === values.confirmPassword, {
    message: 'Passwords do not match',
    path: ['confirmPassword'],
  });

/**
 * Type for validated accept-invitation form values.
 */
export type AcceptInvitationFormValues = z.infer<typeof acceptInvitationFormSchema>;
