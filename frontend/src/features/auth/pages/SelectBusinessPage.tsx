import { useNavigate, useSearch } from '@tanstack/react-router';
import { Building2, ChevronRight } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { useAuth } from '@/features/auth/useAuth';
import { useSignOut } from '@/features/auth/useSignOut';
import { isSafeInternalRedirectPath } from '@/lib/utils';

/**
 * Business selector shown when an account belongs to multiple tenants and must choose one.
 */
export function SelectBusinessPage() {
  const { t: translate } = useTranslation();
  const navigate = useNavigate();
  const searchParams = useSearch({ strict: false }) as { redirect?: string };
  const { tenants, tenant: activeTenant, selectTenant } = useAuth();
  const { signOutWithNotice, isSigningOut } = useSignOut();

  const [selectingTenantId, setSelectingTenantId] = useState<string | null>(null);
  const [selectError, setSelectError] = useState<unknown>(null);

  const safeRedirectPath = isSafeInternalRedirectPath(searchParams.redirect);

  async function handleSelectTenant(tenantId: string): Promise<void> {
    setSelectError(null);
    setSelectingTenantId(tenantId);
    try {
      await selectTenant(tenantId);
      await navigate({ to: safeRedirectPath ?? '/', replace: true });
    } catch (error) {
      setSelectError(error);
      setSelectingTenantId(null);
    }
  }

  return (
    <main className="flex min-h-screen items-center justify-center bg-background px-4 py-12">
      <div className="w-full max-w-lg space-y-4">
        <Card>
          <CardHeader>
            <CardTitle>{translate('auth.chooseBusinessTitle')}</CardTitle>
            <CardDescription>{translate('auth.chooseBusinessSubtitle')}</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <ProblemAlert error={selectError} />

            <ul className="space-y-2">
              {tenants.map((tenantOption) => {
                const isSelectedCurrent = activeTenant?.id === tenantOption.id;
                const isPending = selectingTenantId === tenantOption.id;
                return (
                  <li key={tenantOption.id}>
                    <button
                      type="button"
                      disabled={selectingTenantId !== null}
                      onClick={() => void handleSelectTenant(tenantOption.id)}
                      className="flex w-full items-center justify-between rounded-md border border-border bg-surface px-4 py-3 text-left transition-colors hover:border-border-strong hover:bg-surface-subtle focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring disabled:opacity-60 cursor-pointer"
                    >
                      <span className="flex items-center gap-3">
                        <span className="flex h-9 w-9 items-center justify-center rounded-md bg-primary-subtle text-primary-subtle-foreground">
                          <Building2 className="h-4 w-4" aria-hidden="true" />
                        </span>
                        <span>
                          <span className="block text-sm font-medium text-foreground">
                            {tenantOption.name}
                          </span>
                          {isSelectedCurrent ? (
                            <span className="block text-xs text-muted-foreground">
                              {translate('shell.currentBusiness')}
                            </span>
                          ) : null}
                        </span>
                      </span>
                      <span className="flex items-center gap-1 text-xs font-medium text-muted-foreground">
                        {isPending ? translate('auth.choosingBusiness') : null}
                        <ChevronRight className="h-4 w-4" aria-hidden="true" />
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>

            <div className="flex justify-end border-t border-border pt-3">
              <Button
                variant="ghost"
                size="sm"
                disabled={selectingTenantId !== null || isSigningOut}
                onClick={() => void signOutWithNotice()}
              >
                {translate('auth.signOut')}
              </Button>
            </div>
          </CardContent>
        </Card>
      </div>
    </main>
  );
}
