import { zodResolver } from '@hookform/resolvers/zod';
import { useEffect, useRef, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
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
import { NativeSelect } from '@/components/ui/native-select';
import type { MasterItemResponseDTO, MasterTypeResponseDTO } from '@/features/master/master-api';
import {
  createMasterItemFormSchema,
  type MasterItemFormValues,
} from '@/features/master/master-form-schema';
import { MasterColorSwatch } from '@/features/master/MasterColorSwatch';
import { useMasterMutations } from '@/features/master/useMaster';
import { applyProblemFieldErrors } from '@/lib/problem';

const MASTER_ITEM_FORM_FIELDS = new Set(['code', 'label', 'category', 'color', 'sortOrder']);

/**
 * Props for MasterItemFormDialog.
 */
export interface MasterItemFormDialogProps {
  open: boolean;
  onOpenChange: (nextOpen: boolean) => void;
  masterType: MasterTypeResponseDTO;
  existingItem?: MasterItemResponseDTO | null;
}

/**
 * Accessible modal dialog for creating or editing a master list item.
 * Locks code and category on system items, validates OpenAPI limits/patterns, and preserves
 * typed input across MASTER_ITEM_VERSION_CONFLICT reloads so the user can retry cleanly.
 */
export function MasterItemFormDialog({
  open,
  onOpenChange,
  masterType,
  existingItem = null,
}: MasterItemFormDialogProps) {
  const { t: translate } = useTranslation();
  const { create, update } = useMasterMutations(masterType.code);
  const [serverError, setServerError] = useState<unknown>(null);
  const lastInitializedKeyRef = useRef<string | null>(null);

  const isEditing = Boolean(existingItem);
  const isSystemLocked = Boolean(existingItem?.system);
  const isPending = create.isPending || update.isPending;
  const showCategoryField =
    masterType.categoryRequired ||
    masterType.categories.length > 0 ||
    Boolean(existingItem?.category);

  const form = useForm<MasterItemFormValues>({
    resolver: zodResolver(
      createMasterItemFormSchema(
        {
          isEditing,
          categoryRequired: masterType.categoryRequired,
          supportsColor: masterType.supportsColor,
        },
        translate,
      ),
    ),
    defaultValues: {
      code: '',
      label: '',
      category: '',
      color: '',
      sortOrder: '',
    },
  });

  useEffect(() => {
    setServerError(null);
    if (!open) {
      lastInitializedKeyRef.current = null;
    }
  }, [open]);

  // Initialize form values only when opening or switching items, never on version-conflict refetch.
  useEffect(() => {
    if (!open) {
      return;
    }
    const initializationKey = `${masterType.code}:${existingItem?.id ?? 'new'}`;
    if (lastInitializedKeyRef.current === initializationKey) {
      return;
    }
    lastInitializedKeyRef.current = initializationKey;
    form.reset({
      code: existingItem?.code ?? '',
      label: existingItem?.label ?? '',
      category: existingItem?.category ?? '',
      color: existingItem?.color ?? '',
      sortOrder: existingItem ? String(existingItem.sortOrder) : '',
    });
  }, [open, masterType.code, existingItem, form]);

  const watchedColor = form.watch('color');

  const categoryOptions = [...masterType.categories];
  if (existingItem?.category && !categoryOptions.includes(existingItem.category)) {
    categoryOptions.push(existingItem.category);
  }

  /**
   * Submits create or update payload with trimmed fields and optimistic version on edit.
   */
  async function handleMasterItemSubmit(values: MasterItemFormValues): Promise<void> {
    setServerError(null);
    const trimmedCode = values.code.trim();
    const trimmedLabel = values.label.trim();
    const trimmedCategory = values.category.trim();
    const trimmedColor = values.color.trim();
    const trimmedSortOrder = values.sortOrder.trim();
    const parsedSortOrder = trimmedSortOrder ? Number.parseInt(trimmedSortOrder, 10) : undefined;

    try {
      if (existingItem) {
        await update.mutateAsync({
          itemId: existingItem.id,
          payload: {
            code: existingItem.system ? existingItem.code : trimmedCode,
            label: trimmedLabel,
            category: existingItem.system
              ? (existingItem.category ?? undefined)
              : trimmedCategory || undefined,
            color: masterType.supportsColor ? trimmedColor || undefined : undefined,
            sortOrder: parsedSortOrder ?? existingItem.sortOrder,
            version: existingItem.version,
          },
        });
      } else {
        await create.mutateAsync({
          code: trimmedCode || undefined,
          label: trimmedLabel,
          category: showCategoryField ? trimmedCategory || undefined : undefined,
          color: masterType.supportsColor ? trimmedColor || undefined : undefined,
          sortOrder: parsedSortOrder,
        });
      }

      showToast({
        title: translate(isEditing ? 'master.updatedToast' : 'master.createdToast'),
        variant: 'success',
      });
      onOpenChange(false);
    } catch (error) {
      setServerError(error);
      applyProblemFieldErrors(error, form.setError, MASTER_ITEM_FORM_FIELDS);
    }
  }

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>
            {existingItem
              ? translate('master.form.editTitle', { label: existingItem.label })
              : translate('master.form.createTitle', { listName: masterType.name })}
          </DialogTitle>
        </DialogHeader>

        <form onSubmit={form.handleSubmit(handleMasterItemSubmit)} noValidate className="space-y-4">
          {serverError ? <ProblemAlert error={serverError} /> : null}

          <FormField
            label={translate('master.form.labelLabel')}
            error={form.formState.errors.label?.message}
            required
          >
            {(controlProps) => <Input {...controlProps} type="text" {...form.register('label')} />}
          </FormField>

          <FormField
            label={translate('master.form.codeLabel')}
            hint={translate(
              isSystemLocked
                ? 'master.form.codeSystemHint'
                : isEditing
                  ? 'master.form.codeEditHint'
                  : 'master.form.codeCreateHint',
            )}
            error={form.formState.errors.code?.message}
            required={isEditing}
          >
            {(controlProps) => (
              <Input
                {...controlProps}
                type="text"
                disabled={isSystemLocked}
                readOnly={isSystemLocked}
                placeholder="NEW_STATUS"
                {...form.register('code')}
              />
            )}
          </FormField>

          {showCategoryField ? (
            <FormField
              label={translate('master.form.categoryLabel')}
              hint={isSystemLocked ? translate('master.form.categorySystemHint') : undefined}
              error={form.formState.errors.category?.message}
              required={masterType.categoryRequired}
            >
              {(controlProps) =>
                categoryOptions.length > 0 ? (
                  <NativeSelect
                    {...controlProps}
                    disabled={isSystemLocked}
                    {...form.register('category')}
                  >
                    <option value="">{translate('master.form.chooseCategory')}</option>
                    {categoryOptions.map((categoryOption) => (
                      <option key={categoryOption} value={categoryOption}>
                        {categoryOption}
                      </option>
                    ))}
                  </NativeSelect>
                ) : (
                  <Input
                    {...controlProps}
                    type="text"
                    disabled={isSystemLocked}
                    readOnly={isSystemLocked}
                    {...form.register('category')}
                  />
                )
              }
            </FormField>
          ) : null}

          {masterType.supportsColor ? (
            <FormField
              label={translate('master.form.colorLabel')}
              hint={translate('master.form.colorHint')}
              error={form.formState.errors.color?.message}
            >
              {(controlProps) => (
                <div className="flex items-center gap-2.5">
                  <Input
                    {...controlProps}
                    type="text"
                    placeholder="#2563EB"
                    {...form.register('color')}
                  />
                  <MasterColorSwatch color={watchedColor} />
                </div>
              )}
            </FormField>
          ) : null}

          <FormField
            label={translate('master.form.sortOrderLabel')}
            hint={translate('master.form.sortOrderHint')}
            error={form.formState.errors.sortOrder?.message}
          >
            {(controlProps) => (
              <Input
                {...controlProps}
                type="number"
                min={0}
                max={100000}
                step={1}
                {...form.register('sortOrder')}
              />
            )}
          </FormField>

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
                ? translate('master.form.saving')
                : isEditing
                  ? translate('master.form.saveSubmit')
                  : translate('master.form.createSubmit')}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
