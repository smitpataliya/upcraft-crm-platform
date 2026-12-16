import { Link, useBlocker, useParams } from '@tanstack/react-router';
import { ArrowLeft, Lock } from 'lucide-react';
import { useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '@/components/kit/ConfirmDialog';
import { PageHeader } from '@/components/kit/PageHeader';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { StatusBadge } from '@/components/kit/StatusBadge';
import { showToast } from '@/components/kit/toast-store';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { Switch } from '@/components/ui/switch';
import { useAccess, usePagesQuery } from '@/features/access/useAccess';
import {
  buildMatrixDraft,
  grantAll,
  groupPages,
  isMatrixChanged,
  setRead,
  setWrite,
  toAccessRows,
  type MatrixDraft,
} from '@/features/roles/matrix-rules';
import type { RoleDetailResponseDTO } from '@/features/roles/roles-api';
import { useRoleDetailQuery, useRoleMutations } from '@/features/roles/useRoles';
import { ApiProblemError } from '@/lib/problem';

/**
 * Role page: the page-access matrix with Read and Write switches. Edits are kept in a draft until
 * saved; an unsaved-changes bar offers Save and Discard, and leaving with unsaved edits asks first.
 */
export function RoleDetailPage() {
  const { t: translate } = useTranslation();
  const { roleId } = useParams({ strict: false }) as { roleId: string };
  const access = useAccess('ROLES_AND_ACCESS');
  const roleQuery = useRoleDetailQuery(roleId);
  const pagesQuery = usePagesQuery();

  const backLink = (
    <Link
      to="/roles"
      className="inline-flex items-center gap-1.5 text-sm text-primary underline-offset-4 hover:underline"
    >
      <ArrowLeft className="h-4 w-4" aria-hidden="true" />
      {translate('roles.backToRoles')}
    </Link>
  );

  if (roleQuery.isError || pagesQuery.isError) {
    const error = roleQuery.error ?? pagesQuery.error;
    const notFound = error instanceof ApiProblemError && error.status === 404;
    return (
      <div className="space-y-4">
        {backLink}
        {notFound ? (
          <h1 className="text-xl font-semibold">{translate('roles.roleNotFoundTitle')}</h1>
        ) : null}
        <ProblemAlert error={error} />
        {notFound ? null : (
          <Button
            variant="outline"
            onClick={() => {
              void roleQuery.refetch();
              void pagesQuery.refetch();
            }}
          >
            {translate('common.retry')}
          </Button>
        )}
      </div>
    );
  }

  if (!roleQuery.data || !pagesQuery.data) {
    return (
      <div className="space-y-4" aria-busy="true" aria-label={translate('common.loading')}>
        {backLink}
        <Skeleton className="h-8 w-64" />
        <Skeleton className="h-64 w-full" />
      </div>
    );
  }

  return (
    <RoleMatrixEditor
      key={roleQuery.data.id}
      role={roleQuery.data}
      registry={pagesQuery.data}
      canWrite={access.canWrite}
      backLink={backLink}
    />
  );
}

interface RoleMatrixEditorProps {
  role: RoleDetailResponseDTO;
  registry: NonNullable<ReturnType<typeof usePagesQuery>['data']>;
  canWrite: boolean;
  backLink: React.ReactNode;
}

function RoleMatrixEditor({ role, registry, canWrite, backLink }: RoleMatrixEditorProps) {
  const { t: translate } = useTranslation();
  const { saveAccess } = useRoleMutations();
  const editable = canWrite && !role.system;

  const savedDraft = useMemo(() => buildMatrixDraft(registry, role.pages), [registry, role.pages]);
  // The draft belongs to one saved version; when the server's version changes (save, or a reload
  // after a conflict) the draft is replaced by what the server now holds.
  const [draftState, setDraftState] = useState<{ version: number; draft: MatrixDraft }>({
    version: role.version,
    draft: savedDraft,
  });
  const [saveError, setSaveError] = useState<unknown>(null);
  const [saving, setSaving] = useState(false);

  const draft = draftState.version === role.version ? draftState.draft : savedDraft;
  const changed = editable && isMatrixChanged(draft, registry, role.pages);

  const blocker = useBlocker({
    shouldBlockFn: () => changed && !saving,
    enableBeforeUnload: () => changed,
    withResolver: true,
  });

  function updateDraft(next: MatrixDraft): void {
    setDraftState({ version: role.version, draft: next });
  }

  async function handleSave(): Promise<void> {
    setSaveError(null);
    setSaving(true);
    try {
      await saveAccess.mutateAsync({
        roleId: role.id,
        request: { version: role.version, pages: toAccessRows(draft, registry) },
      });
      showToast({
        title: translate('roles.matrixSavedToast'),
        description: translate('roles.propagationNote'),
        variant: 'success',
      });
    } catch (error) {
      if (error instanceof ApiProblemError && error.code === 'ROLE_VERSION_CONFLICT') {
        showToast({ title: translate('roles.matrixReloadedToast'), variant: 'warning' });
      } else {
        setSaveError(error);
      }
    } finally {
      setSaving(false);
    }
  }

  const groups = groupPages(registry);

  return (
    <div className="space-y-4 pb-20">
      {backLink}
      <PageHeader
        title={role.name}
        subtitle={role.description ?? translate('roles.noDescription')}
        actions={
          role.system ? <StatusBadge tone="neutral" label={translate('roles.systemBadge')} /> : null
        }
      />

      {role.system ? (
        <div
          role="status"
          className="flex items-start gap-2 rounded-md border border-border bg-surface-subtle p-3 text-sm"
        >
          <Lock className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          {translate('roles.systemReadOnlyNotice')}
        </div>
      ) : null}

      <ProblemAlert error={saveError} />

      {editable ? (
        <div className="flex flex-wrap gap-2">
          <Button
            variant="outline"
            size="sm"
            onClick={() => updateDraft(grantAll(draft, registry, 'read'))}
          >
            {translate('roles.allRead')}
          </Button>
          <Button
            variant="outline"
            size="sm"
            onClick={() => updateDraft(grantAll(draft, registry, 'write'))}
          >
            {translate('roles.allWrite')}
          </Button>
        </div>
      ) : null}

      <div className="overflow-x-auto rounded-md border border-border">
        <table
          className="w-full text-sm"
          aria-label={translate('roles.matrixLabel', { name: role.name })}
        >
          <thead className="bg-surface-subtle text-left">
            <tr>
              <th scope="col" className="px-3 py-2 font-medium">
                {translate('roles.matrixPageColumn')}
              </th>
              <th scope="col" className="w-24 px-3 py-2 font-medium">
                {translate('roles.matrixReadColumn')}
              </th>
              <th scope="col" className="w-24 px-3 py-2 font-medium">
                {translate('roles.matrixWriteColumn')}
              </th>
            </tr>
          </thead>
          {groups.map((group) => (
            <tbody key={group.groupCode} className="border-t border-border">
              <tr className="bg-surface-subtle/60">
                <th
                  scope="colgroup"
                  colSpan={3}
                  className="px-3 py-1.5 text-left text-xs font-semibold text-subtle-foreground"
                >
                  {translate(`shell.groups.${group.groupCode}`, { defaultValue: group.groupCode })}
                </th>
              </tr>
              {group.pages.map((page) => {
                const cell = role.system
                  ? { read: true, write: true }
                  : (draft[page.code] ?? { read: false, write: false });
                const locked = !editable || page.adminOnly;
                return (
                  <tr key={page.code} className="border-t border-border/60">
                    <th scope="row" className="px-3 py-2 text-left font-normal">
                      <span className="font-medium">{page.name}</span>
                      {page.adminOnly && !role.system ? (
                        <span className="ml-2 inline-flex items-center gap-1 text-xs text-muted-foreground">
                          <Lock className="h-3 w-3" aria-hidden="true" />
                          {translate('roles.adminOnlyLocked')}
                        </span>
                      ) : null}
                      <span className="block text-xs text-muted-foreground">
                        {page.description}
                      </span>
                    </th>
                    <td className="px-3 py-2">
                      <Switch
                        checked={cell.read}
                        disabled={locked}
                        aria-label={translate('roles.readLabel', { page: page.name })}
                        onCheckedChange={(checked) => updateDraft(setRead(draft, page, checked))}
                      />
                    </td>
                    <td className="px-3 py-2">
                      <Switch
                        checked={cell.write}
                        disabled={locked}
                        aria-label={translate('roles.writeLabel', { page: page.name })}
                        onCheckedChange={(checked) => updateDraft(setWrite(draft, page, checked))}
                      />
                    </td>
                  </tr>
                );
              })}
            </tbody>
          ))}
        </table>
      </div>

      {changed ? (
        <div
          role="region"
          aria-label={translate('roles.unsavedBarLabel')}
          className="fixed inset-x-0 bottom-0 z-40 flex flex-wrap items-center justify-between gap-3 border-t border-border bg-surface px-6 py-3 shadow-lg"
        >
          <p role="status" className="text-sm font-medium">
            {translate('roles.unsavedChangesMessage')}
          </p>
          <div className="flex gap-2">
            <Button variant="outline" disabled={saving} onClick={() => updateDraft(savedDraft)}>
              {translate('roles.discardChanges')}
            </Button>
            <Button disabled={saving} onClick={() => void handleSave()}>
              {saving ? translate('roles.saving') : translate('common.saveChanges')}
            </Button>
          </div>
        </div>
      ) : null}

      <ConfirmDialog
        open={blocker.status === 'blocked'}
        onOpenChange={(nextOpen) => {
          if (!nextOpen && blocker.status === 'blocked') {
            blocker.reset();
          }
        }}
        title={translate('roles.leaveConfirmTitle')}
        description={translate('roles.leaveConfirmDescription')}
        confirmLabel={translate('roles.leaveConfirmButton')}
        cancelLabel={translate('roles.stayButton')}
        variant="destructive"
        onConfirm={() => {
          if (blocker.status === 'blocked') {
            blocker.proceed();
          }
        }}
      />
    </div>
  );
}
