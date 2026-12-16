import { UserPlus, X } from 'lucide-react';
import { useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '@/components/kit/ConfirmDialog';
import { DataTable } from '@/components/kit/DataTable';
import { createDataTableColumnHelper } from '@/components/kit/data-table-utils';
import { PageHeader } from '@/components/kit/PageHeader';
import { StatusBadge, type StatusBadgeTone } from '@/components/kit/StatusBadge';
import { showToast } from '@/components/kit/toast-store';
import { Button } from '@/components/ui/button';
import { NativeSelect } from '@/components/ui/native-select';
import { useAccess } from '@/features/access/useAccess';
import { useRolesQuery } from '@/features/roles/useRoles';
import { InviteMemberDialog } from '@/features/users/InviteMemberDialog';
import {
  countActiveAdmins,
  getMemberActions,
  hasMemberJoined,
  type MemberRuleContext,
} from '@/features/users/member-rules';
import { useMemberMutations, useMembersQuery } from '@/features/users/useMembers';
import type { MemberResponseDTO } from '@/features/users/users-api';
import { describeExpiry, formatDateTime } from '@/lib/format-date';
import { getProblemMessage, getProblemTraceId } from '@/lib/problem';

type StatusFilter = 'ALL' | MemberResponseDTO['status'];

const STATUS_FILTERS: { value: StatusFilter; labelKey: string }[] = [
  { value: 'ALL', labelKey: 'users.filterAll' },
  { value: 'ACTIVE', labelKey: 'users.filterActive' },
  { value: 'INVITED', labelKey: 'users.filterInvited' },
  { value: 'DISABLED', labelKey: 'users.filterDisabled' },
];

const STATUS_TONES: Record<MemberResponseDTO['status'], StatusBadgeTone> = {
  ACTIVE: 'success',
  INVITED: 'warning',
  DISABLED: 'neutral',
};

const columnHelper = createDataTableColumnHelper<MemberResponseDTO>();

/**
 * Users screen: lists the business's members and lets an Admin invite people, change roles, disable
 * and enable members, and resend or revoke invitations. The server decides what is allowed; the
 * screen only avoids offering what it already knows will be refused.
 */
export function UsersPage() {
  const { t: translate } = useTranslation();
  const access = useAccess('USERS');
  const membersQuery = useMembersQuery();
  const rolesQuery = useRolesQuery();
  const { invite, update, resend, revoke } = useMemberMutations();

  const [statusFilter, setStatusFilter] = useState<StatusFilter>('ALL');
  const [inviteOpen, setInviteOpen] = useState(false);
  const [memberToDisable, setMemberToDisable] = useState<MemberResponseDTO | null>(null);
  const [memberToRevoke, setMemberToRevoke] = useState<MemberResponseDTO | null>(null);
  const [rowPendingId, setRowPendingId] = useState<string | null>(null);
  const [emailNotSentFor, setEmailNotSentFor] = useState<string | null>(null);

  const members = useMemo(() => membersQuery.data ?? [], [membersQuery.data]);
  const roles = useMemo(() => rolesQuery.data ?? [], [rolesQuery.data]);
  const rolesReady = rolesQuery.isSuccess;
  const canWrite = access.canWrite;

  const ruleContext: MemberRuleContext = useMemo(() => {
    const adminRoleId = roles.find((role) => role.system)?.id ?? null;
    return { adminRoleId, activeAdminCount: countActiveAdmins(members, adminRoleId) };
  }, [members, roles]);

  const visibleMembers = useMemo(
    () =>
      statusFilter === 'ALL' ? members : members.filter((member) => member.status === statusFilter),
    [members, statusFilter],
  );

  function reportFailure(error: unknown): void {
    showToast({
      title: getProblemMessage(error, translate),
      variant: 'destructive',
      traceId: getProblemTraceId(error),
    });
  }

  async function runRowAction(
    member: MemberResponseDTO,
    action: () => Promise<unknown>,
    successTitle: string,
  ): Promise<boolean> {
    setRowPendingId(member.id);
    try {
      await action();
      showToast({ title: successTitle, variant: 'success' });
      return true;
    } catch (error) {
      reportFailure(error);
      return false;
    } finally {
      setRowPendingId(null);
    }
  }

  async function handleRoleChange(member: MemberResponseDTO, roleId: string): Promise<void> {
    if (roleId === member.roleId) {
      return;
    }
    await runRowAction(
      member,
      () =>
        update.mutateAsync({ membershipId: member.id, body: { roleId, version: member.version } }),
      translate('users.roleUpdatedToast'),
    );
  }

  async function handleEnable(member: MemberResponseDTO): Promise<void> {
    await runRowAction(
      member,
      () =>
        update.mutateAsync({
          membershipId: member.id,
          body: { status: 'ACTIVE', version: member.version },
        }),
      translate('users.memberEnabledToast'),
    );
  }

  async function handleDisableConfirmed(): Promise<void> {
    const member = memberToDisable;
    if (member === null) {
      return;
    }
    await runRowAction(
      member,
      () =>
        update.mutateAsync({
          membershipId: member.id,
          body: { status: 'DISABLED', version: member.version },
        }),
      translate('users.memberDisabledToast'),
    );
    setMemberToDisable(null);
  }

  async function handleResend(member: MemberResponseDTO): Promise<void> {
    setRowPendingId(member.id);
    try {
      const result = await resend.mutateAsync(member.id);
      showToast({ title: translate('users.resendSentToast'), variant: 'success' });
      if (!result.invitationEmailSent) {
        setEmailNotSentFor(member.email);
      }
    } catch (error) {
      reportFailure(error);
    } finally {
      setRowPendingId(null);
    }
  }

  async function handleRevokeConfirmed(): Promise<void> {
    const member = memberToRevoke;
    if (member === null) {
      return;
    }
    await runRowAction(
      member,
      () => revoke.mutateAsync(member.id),
      translate('users.invitationRevokedToast'),
    );
    setMemberToRevoke(null);
  }

  const columns = useMemo(
    () => [
      columnHelper.accessor('email', {
        id: 'email',
        header: translate('users.columns.email'),
        cell: (info) => <span className="font-medium">{info.getValue()}</span>,
      }),
      columnHelper.accessor((member) => member.fullName ?? '', {
        id: 'fullName',
        header: translate('users.columns.fullName'),
        cell: (info) =>
          info.row.original.fullName ?? (
            <span className="text-muted-foreground">{translate('users.waitingToJoin')}</span>
          ),
      }),
      columnHelper.accessor('roleName', {
        id: 'role',
        header: translate('users.columns.role'),
        cell: (info) => {
          const member = info.row.original;
          const actions = getMemberActions(member, ruleContext);
          if (!canWrite || !actions.canChangeRole || !rolesReady) {
            return (
              <span>
                {member.roleName}
                {actions.isLastActiveAdmin && canWrite ? (
                  <span className="mt-0.5 block text-xs text-muted-foreground">
                    {translate('users.lastAdminHint')}
                  </span>
                ) : null}
              </span>
            );
          }
          return (
            <NativeSelect
              aria-label={translate('users.roleSelectLabel', { email: member.email })}
              value={member.roleId}
              disabled={rowPendingId === member.id}
              onChange={(event) => void handleRoleChange(member, event.target.value)}
            >
              {roles.map((role) => (
                <option key={role.id} value={role.id}>
                  {role.name}
                </option>
              ))}
            </NativeSelect>
          );
        },
      }),
      columnHelper.accessor('status', {
        id: 'status',
        header: translate('users.columns.status'),
        cell: (info) => (
          <StatusBadge
            tone={STATUS_TONES[info.getValue()]}
            label={translate(`users.statusLabels.${info.getValue()}`)}
          />
        ),
      }),
      columnHelper.accessor((member) => member.lastLoginAt ?? '', {
        id: 'lastLogin',
        header: translate('users.columns.lastLogin'),
        cell: (info) => {
          const lastLoginAt = info.row.original.lastLoginAt;
          return lastLoginAt ? formatDateTime(lastLoginAt) : translate('users.neverSignedIn');
        },
      }),
      columnHelper.accessor((member) => member.invitationExpiresAt ?? '', {
        id: 'invitationExpiry',
        header: translate('users.columns.invitationExpires'),
        cell: (info) => {
          const expiresAt = info.row.original.invitationExpiresAt;
          if (!expiresAt || hasMemberJoined(info.row.original)) {
            return <span aria-hidden="true">—</span>;
          }
          const expiry = describeExpiry(expiresAt);
          return expiry.isPast ? translate('users.expired') : expiry.relativeText;
        },
      }),
      ...(canWrite
        ? [
            columnHelper.display({
              id: 'actions',
              header: translate('common.actions'),
              enableHiding: false,
              cell: (info) => {
                const member = info.row.original;
                const actions = getMemberActions(member, ruleContext);
                const isPending = rowPendingId === member.id;
                const label = (actionKey: string) =>
                  translate('users.rowActionLabel', {
                    action: translate(`users.actions.${actionKey}`),
                    email: member.email,
                  });
                return (
                  <div className="flex flex-wrap gap-2">
                    {actions.canResend ? (
                      <Button
                        variant="outline"
                        size="sm"
                        disabled={isPending}
                        aria-label={label('resend')}
                        onClick={() => void handleResend(member)}
                      >
                        {translate('users.actions.resend')}
                      </Button>
                    ) : null}
                    {actions.canRevoke ? (
                      <Button
                        variant="outline"
                        size="sm"
                        disabled={isPending}
                        aria-label={label('revoke')}
                        onClick={() => setMemberToRevoke(member)}
                      >
                        {translate('users.actions.revoke')}
                      </Button>
                    ) : null}
                    {actions.canDisable ? (
                      <Button
                        variant="outline"
                        size="sm"
                        disabled={isPending}
                        aria-label={label('disable')}
                        onClick={() => setMemberToDisable(member)}
                      >
                        {translate('users.actions.disable')}
                      </Button>
                    ) : null}
                    {actions.canEnable ? (
                      <Button
                        variant="outline"
                        size="sm"
                        disabled={isPending}
                        aria-label={label('enable')}
                        onClick={() => void handleEnable(member)}
                      >
                        {translate('users.actions.enable')}
                      </Button>
                    ) : null}
                  </div>
                );
              },
            }),
          ]
        : []),
    ],
    // The handlers only use stable setters and mutation functions, so they are safe to leave out.
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [translate, canWrite, roles, rolesReady, ruleContext, rowPendingId],
  );

  return (
    <div className="space-y-4">
      <PageHeader
        title={translate('users.title')}
        subtitle={translate('users.subtitle')}
        actions={
          canWrite ? (
            <Button onClick={() => setInviteOpen(true)} disabled={!rolesReady}>
              <UserPlus className="h-4 w-4" aria-hidden="true" />
              {translate('users.inviteButton')}
            </Button>
          ) : null
        }
      />

      {rolesQuery.isError ? (
        <div
          role="status"
          className="rounded-md border border-warning/40 bg-warning/10 p-3 text-sm"
        >
          {translate('users.rolesLoadFailed')}{' '}
          <Button variant="ghost" size="sm" onClick={() => void rolesQuery.refetch()}>
            {translate('common.retry')}
          </Button>
        </div>
      ) : null}

      {emailNotSentFor !== null ? (
        <div
          role="status"
          className="flex items-start justify-between gap-3 rounded-md border border-warning/40 bg-warning/10 p-3 text-sm"
        >
          <p>
            <strong className="font-medium">
              {translate('users.emailNotSentNotice', { email: emailNotSentFor })}
            </strong>{' '}
            {translate('users.emailNotSentWarning')}
          </p>
          <Button
            variant="ghost"
            size="icon"
            aria-label={translate('common.dismissNotification')}
            onClick={() => setEmailNotSentFor(null)}
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </Button>
        </div>
      ) : null}

      <DataTable
        ariaLabel={translate('users.title')}
        columns={columns}
        data={visibleMembers}
        getRowId={(member) => member.id}
        isLoading={membersQuery.isLoading}
        error={membersQuery.error}
        onRetry={() => void membersQuery.refetch()}
        searchPlaceholder={translate('users.searchPlaceholder')}
        emptyTitle={translate('users.emptyTitle')}
        emptyDescription={translate('users.emptyDescription')}
        toolbarContent={
          <div
            role="group"
            aria-label={translate('users.statusFilterLabel')}
            className="flex gap-1"
          >
            {STATUS_FILTERS.map((filter) => (
              <Button
                key={filter.value}
                variant={statusFilter === filter.value ? 'default' : 'outline'}
                size="sm"
                aria-pressed={statusFilter === filter.value}
                onClick={() => setStatusFilter(filter.value)}
              >
                {translate(filter.labelKey)}
              </Button>
            ))}
          </div>
        }
      />

      <InviteMemberDialog
        open={inviteOpen}
        onOpenChange={setInviteOpen}
        roles={roles}
        onInvite={(request) => invite.mutateAsync(request)}
        onInvited={(result) => {
          setInviteOpen(false);
          showToast({
            title: translate('users.inviteSentToast', { email: result.member.email }),
            variant: 'success',
          });
          setEmailNotSentFor(result.invitationEmailSent ? null : result.member.email);
        }}
      />

      <ConfirmDialog
        open={memberToDisable !== null}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setMemberToDisable(null);
          }
        }}
        title={translate('users.disableConfirmTitle', { email: memberToDisable?.email ?? '' })}
        description={translate('users.disableConfirmDescription')}
        confirmLabel={translate('users.disableConfirmButton')}
        variant="destructive"
        isPending={rowPendingId !== null && rowPendingId === memberToDisable?.id}
        onConfirm={handleDisableConfirmed}
      />

      <ConfirmDialog
        open={memberToRevoke !== null}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setMemberToRevoke(null);
          }
        }}
        title={translate('users.revokeConfirmTitle', { email: memberToRevoke?.email ?? '' })}
        description={translate('users.revokeConfirmDescription')}
        confirmLabel={translate('users.revokeConfirmButton')}
        variant="destructive"
        isPending={rowPendingId !== null && rowPendingId === memberToRevoke?.id}
        onConfirm={handleRevokeConfirmed}
      />
    </div>
  );
}
