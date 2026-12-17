import { z } from 'zod';

export const MASTER_CODE_PATTERN = /^[A-Z][A-Z0-9_]*$/;
export const MASTER_COLOR_PATTERN = /^#[0-9A-Fa-f]{6}$/;
export const MASTER_SORT_ORDER_MAX = 100_000;

/**
 * Options controlling conditional validation rules in createMasterItemFormSchema.
 */
export interface MasterItemFormSchemaOptions {
  isEditing: boolean;
  categoryRequired: boolean;
  supportsColor: boolean;
}

/**
 * Builds the Zod validation schema for creating or editing a master list item matching OpenAPI limits.
 */
export function createMasterItemFormSchema(
  options: MasterItemFormSchemaOptions,
  translate: (key: string) => string,
) {
  return z.object({
    code: z
      .string()
      .trim()
      .max(60, translate('master.validation.codeTooLong'))
      .refine((value) => !options.isEditing || value.length > 0, {
        message: translate('master.validation.codeRequired'),
      })
      .refine((value) => !value || MASTER_CODE_PATTERN.test(value), {
        message: translate('master.validation.codeFormat'),
      }),
    label: z
      .string()
      .trim()
      .min(1, translate('master.validation.labelRequired'))
      .max(120, translate('master.validation.labelTooLong')),
    category: z
      .string()
      .trim()
      .max(40, translate('master.validation.categoryTooLong'))
      .refine((value) => !options.categoryRequired || value.length > 0, {
        message: translate('master.validation.categoryRequired'),
      }),
    color: z
      .string()
      .trim()
      .refine((value) => !options.supportsColor || !value || MASTER_COLOR_PATTERN.test(value), {
        message: translate('master.validation.invalidColor'),
      }),
    sortOrder: z
      .string()
      .trim()
      .refine(
        (value) => {
          if (!value) {
            return true;
          }
          if (!/^\d+$/.test(value)) {
            return false;
          }
          const parsedOrder = Number.parseInt(value, 10);
          return parsedOrder >= 0 && parsedOrder <= MASTER_SORT_ORDER_MAX;
        },
        {
          message: translate('master.validation.invalidSortOrder'),
        },
      ),
  });
}

export type MasterItemFormValues = z.infer<ReturnType<typeof createMasterItemFormSchema>>;
