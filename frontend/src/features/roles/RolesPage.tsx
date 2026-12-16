import { Link } from '@tanstack/react-router';
import { Plus } from 'lucide-react';
import { useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '@/components/kit/ConfirmDialog';
import { DataTable } from '@/components/kit/DataTable';
import { createDataTableColumnHelper } from '@/components/kit/data-table-utils';
import { PageHeader } from '@/components/kit/PageHeader';
import { StatusBadge } from '@/components/kit/StatusBadge';
import { showToast } from '@/components/kit/toast-store';
import { Button, buttonVariants } from '@/components/ui/button';
import { useAccess } from '@/features/access/useAccess';
import { RoleFormDialog, type RoleFormMode } from '@/features/roles/RoleFormDialog';
import type { RoleSummaryResponseDTO } from '@/features/roles/roles-api';
import { useRoleMutations, useRolesQuery } from '@/features/roles/useRoles';
import { getProblemMessage, getProblemTraceId } from '@/lib/problem';
import { cn } from '@/lib/utils';

const columnHelper = createDataTableColumnHelper<RoleSummaryResponseDTO>();

type FormState = { mode: RoleFormMode; roleId: string | null } | null;

/**
 * Roles and access list: roles with their member counts, and for an Admin create, clone, rename
 * and delete. Permissions are edited on the role's own page.
 */
export function RolesPage() {
  const { t: translate } = useTranslation();
  const access = useAccess('ROLES_AND_ACCESS');
  const rolesQuery = useRolesQuery();
  const { create, clone, rename, remove } = useRoleMutations();
  const [formState, setFormState] = useState<FormState>(null);
  const [roleToDelete, setRoleToDelete] = useState<RoleSummaryResponseDTO | null>(null);
  const [deletePending, setDeletePending] = useState(false);

  const canWrite = access.canWrite;
  const roles = useMemo(() => rolesQuery.data ?? [], [rolesQuery.data]);
  // Looked up live so a version that changes after a reload is the one sent.
  const formRole = roles.find((role) => role.id === formState?.roleId) ?? null;

  async function handleFormSubmit(values: { name: string; description: string }): Promise<void> {
    if (formState === null) {
      return;
    }
    if (formState.mode === 'create') {
      await create.mutateAsync({ name: values.name, description: values.description });
      showToast({ title: translate('roles.roleCreatedToast'), variant: 'success' });
    } else if (formState.mode === 'clone' && formRole) {
      await clone.mutateAsync({
        sourceRoleId: formRole.id,
        request: { name: values.name, description: values.description },
      });
      showToast({ title: translate('roles.roleClonedToast'), variant: 'success' });
    } else if (formState.mode === 'rename' && formRole) {
      await rename.mutateAsync({
        roleId: formRole.id,
        request: { name: values.name, description: values.description, version: formRole.version },
      });
      showToast({ title: translate('roles.roleUpdatedToast'), variant: 'success' });
    }
    setFormState(null);
  }

  async function handleDeleteConfirmed(): Promise<void> {
    if (roleToDelete === null) {
      return;
    }
    setDeletePending(true);
    try {
      await remove.mutateAsync(roleToDelete.id);
      showToast({ title: translate('roles.roleDeletedToast'), variant: 'success' });
    } catch (error) {
      showToast({
        title: getProblemMessage(error, translate),
        variant: 'destructive',
        traceId: getProblemTraceId(error),
      });
    } finally {
      setDeletePending(false);
      setRoleToDelete(null);
    }
  }

  const columns = useMemo(
    () => [
      columnHelper.accessor('name', {
        id: 'name',
        header: translate('roles.columns.name'),
        cell: (info) => {
          const role = info.row.original;
          return (
            <span className="flex flex-wrap items-center gap-2">
              <Link
                to="/roles/$roleId"
                params={{ roleId: role.id }}
                className="font-medium text-primary underline-offset-4 hover:underline"
              >
                {role.name}
              </Link>
              {role.system ? (
                <StatusBadge tone="neutral" label={translate('roles.systemBadge')} />
              ) : null}
            </span>
          );
        },
      }),
      columnHelper.accessor((role) => role.description ?? '', {
        id: 'description',
        header: translate('roles.columns.description'),
        cell: (info) =>
          info.row.original.description ?? (
            <span className="text-muted-foreground">{translate('roles.noDescription')}</span>
          ),
      }),
      columnHelper.accessor('memberCount', {
        id: 'members',
        header: translate('roles.columns.members'),
        cell: (info) => (
          <span className="whitespace-nowrap">
            {translate('roles.memberCount', { count: info.getValue() })}
          </span>
        ),
      }),
      columnHelper.display({
        id: 'actions',
        header: translate('common.actions'),
        enableHiding: false,
        cell: (info) => {
          const role = info.row.original;
          const label = (actionKey: string) =>
            translate('roles.rowActionLabel', {
              action: translate(`roles.actions.${actionKey}`),
              name: role.name,
            });
          const matrixAction = canWrite && !role.system ? 'editMatrix' : 'viewMatrix';
          return (
            <div className="flex flex-wrap items-center gap-2">
              <Link
                to="/roles/$roleId"
                params={{ roleId: role.id }}
                aria-label={label(matrixAction)}
                className={cn(buttonVariants({ variant: 'outline', size: 'sm' }))}
              >
                {translate(`roles.actions.${matrixAction}`)}
              </Link>
              {canWrite ? (
                <Button
                  variant="outline"
                  size="sm"
                  aria-label={label('clone')}
                  onClick={() => setFormState({ mode: 'clone', roleId: role.id })}
                >
                  {translate('roles.actions.clone')}
                </Button>
              ) : null}
              {canWrite && !role.system ? (
                <>
                  <Button
                    variant="outline"
                    size="sm"
                    aria-label={label('rename')}
                    onClick={() => setFormState({ mode: 'rename', roleId: role.id })}
                  >
                    {translate('roles.actions.rename')}
                  </Button>
                  <Button
                    variant="outline"
                    size="sm"
                    aria-label={label('delete')}
                    disabled={role.memberCount > 0}
                    title={role.memberCount > 0 ? translate('roles.deleteInUseHint') : undefined}
                    onClick={() => setRoleToDelete(role)}
                  >
                    {translate('roles.actions.delete')}
                  </Button>
                  {role.memberCount > 0 ? (
                    <span className="sr-only">{translate('roles.deleteInUseHint')}</span>
                  ) : null}
                </>
              ) : null}
            </div>
          );
        },
      }),
    ],
    [translate, canWrite],
  );

  return (
    <div className="space-y-4">
      <PageHeader
        title={translate('roles.title')}
        subtitle={translate('roles.subtitle')}
        actions={
          canWrite ? (
            <Button onClick={() => setFormState({ mode: 'create', roleId: null })}>
              <Plus className="h-4 w-4" aria-hidden="true" />
              {translate('roles.newRoleButton')}
            </Button>
          ) : null
        }
      />

      <DataTable
        ariaLabel={translate('roles.title')}
        columns={columns}
        data={roles}
        getRowId={(role) => role.id}
        isLoading={rolesQuery.isLoading}
        error={rolesQuery.error}
        onRetry={() => void rolesQuery.refetch()}
        searchPlaceholder={translate('roles.searchPlaceholder')}
        emptyTitle={translate('roles.emptyTitle')}
        emptyDescription={translate('roles.emptyDescription')}
      />

      <RoleFormDialog
        open={formState !== null}
        mode={formState?.mode ?? 'create'}
        sourceRole={formRole}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setFormState(null);
          }
        }}
        onSubmit={handleFormSubmit}
      />

      <ConfirmDialog
        open={roleToDelete !== null}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setRoleToDelete(null);
          }
        }}
        title={translate('roles.deleteConfirmTitle', { name: roleToDelete?.name ?? '' })}
        description={translate('roles.deleteConfirmDescription')}
        confirmLabel={translate('roles.deleteConfirmButton')}
        variant="destructive"
        isPending={deletePending}
        onConfirm={handleDeleteConfirmed}
      />
    </div>
  );
}
