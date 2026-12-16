import { Link, useRouterState } from '@tanstack/react-router';
import { Building2, ChevronDown, LogOut, Menu, X } from 'lucide-react';
import type { ReactNode } from 'react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useUiStore } from '@/app/ui-store';
import { ErrorBoundary } from '@/components/kit/ErrorBoundary';
import { showToast } from '@/components/kit/toast-store';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import { Skeleton } from '@/components/ui/skeleton';
import { useCurrentUserQuery, useMyAccessQuery, usePagesQuery } from '@/features/access/useAccess';
import { useAuth } from '@/features/auth/useAuth';
import { BUILT_FEATURE_REGISTRY, isBuiltPageCode, type BuiltFeatureEntry } from '@/lib/permissions';
import { getProblemMessage, getProblemTraceId } from '@/lib/problem';
import { cn } from '@/lib/utils';

interface NavigationGroup {
  groupCode: string;
  entries: BuiltFeatureEntry[];
}

/**
 * Builds grouped sidebar entries by intersecting GET /api/v1/pages with the built feature registry
 * and the caller's read permissions from GET /api/v1/me/access.
 */
function buildVisibleNavigationGroups(
  pages: { code: string; group: string }[] | undefined,
  permissionsMap: Record<string, { read: boolean; write: boolean }> | undefined,
): NavigationGroup[] {
  if (!pages || !permissionsMap) {
    return [];
  }

  const groupsByCode = new Map<string, BuiltFeatureEntry[]>();
  const orderedGroupCodes: string[] = [];

  for (const page of pages) {
    if (!isBuiltPageCode(page.code)) {
      continue;
    }
    const pagePermission = permissionsMap[page.code];
    const hasReadAccess = Boolean(pagePermission?.read || pagePermission?.write);
    if (!hasReadAccess) {
      continue;
    }

    const featureEntry = BUILT_FEATURE_REGISTRY[page.code];
    let groupEntries = groupsByCode.get(page.group);
    if (!groupEntries) {
      groupEntries = [];
      groupsByCode.set(page.group, groupEntries);
      orderedGroupCodes.push(page.group);
    }
    groupEntries.push(featureEntry);
  }

  return orderedGroupCodes.map((groupCode) => ({
    groupCode,
    entries: groupsByCode.get(groupCode) ?? [],
  }));
}

/**
 * Props for the application shell layout.
 */
export interface AppShellProps {
  children: ReactNode;
}

/**
 * Authenticated application shell featuring a grouped access-aware sidebar,
 * responsive tablet/mobile navigation drawer, multi-tenant business switcher,
 * user menu with sign-out, skip link, and route-level ErrorBoundary.
 */
export function AppShell({ children }: AppShellProps) {
  const { t: translate } = useTranslation();
  const { tenant, tenants, selectTenant, signOut } = useAuth();
  const currentUserQuery = useCurrentUserQuery();
  const myAccessQuery = useMyAccessQuery();
  const pagesQuery = usePagesQuery();

  const isMobileSidebarOpen = useUiStore((state) => state.isMobileSidebarOpen);
  const setMobileSidebarOpen = useUiStore((state) => state.setMobileSidebarOpen);
  const [isSwitchingTenant, setIsSwitchingTenant] = useState(false);
  const [isSigningOut, setIsSigningOut] = useState(false);

  const currentPathname = useRouterState({
    select: (state) => state.location.pathname,
  });

  const navigationGroups = buildVisibleNavigationGroups(pagesQuery.data, myAccessQuery.data?.pages);
  const isNavLoading = pagesQuery.isLoading || myAccessQuery.isLoading;

  async function handleSwitchTenant(nextTenantId: string): Promise<void> {
    if (nextTenantId === tenant?.id || isSwitchingTenant) {
      return;
    }
    setIsSwitchingTenant(true);
    try {
      await selectTenant(nextTenantId);
    } catch (error) {
      showToast({
        title: getProblemMessage(error, translate),
        variant: 'destructive',
        traceId: getProblemTraceId(error),
      });
    } finally {
      setIsSwitchingTenant(false);
    }
  }

  async function handleSignOut(): Promise<void> {
    if (isSigningOut) {
      return;
    }
    setIsSigningOut(true);
    try {
      await signOut();
    } finally {
      setIsSigningOut(false);
    }
  }

  const sidebarNavigationContent = (
    <nav aria-label={translate('shell.navigationLabel')} className="flex-1 space-y-5 px-3 py-4">
      {isNavLoading ? (
        <div className="space-y-3" aria-busy="true">
          <Skeleton className="h-4 w-20" />
          <Skeleton className="h-8 w-full" />
          <Skeleton className="h-8 w-full" />
        </div>
      ) : (
        navigationGroups.map((group) => (
          <div key={group.groupCode} className="space-y-1">
            <p className="px-2.5 text-xs font-semibold text-subtle-foreground">
              {translate(`shell.groups.${group.groupCode}`, { defaultValue: group.groupCode })}
            </p>
            <ul className="space-y-0.5">
              {group.entries.map((entry) => {
                const IconComponent = entry.icon;
                const isActive =
                  entry.to === '/'
                    ? currentPathname === '/'
                    : currentPathname === entry.to || currentPathname.startsWith(`${entry.to}/`);
                return (
                  <li key={entry.pageCode}>
                    <Link
                      to={entry.to}
                      onClick={() => setMobileSidebarOpen(false)}
                      aria-current={isActive ? 'page' : undefined}
                      className={cn(
                        'flex items-center gap-2.5 rounded-md px-2.5 py-2 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring',
                        isActive
                          ? 'bg-primary-subtle text-primary-subtle-foreground'
                          : 'text-muted-foreground hover:bg-surface-subtle hover:text-foreground',
                      )}
                    >
                      <IconComponent className="h-4 w-4 shrink-0" aria-hidden={true} />
                      <span>{translate(entry.labelKey)}</span>
                    </Link>
                  </li>
                );
              })}
            </ul>
          </div>
        ))
      )}
    </nav>
  );

  const displayName = currentUserQuery.data?.fullName ?? currentUserQuery.data?.email ?? '';
  const displayEmail = currentUserQuery.data?.email ?? '';
  const roleName = myAccessQuery.data?.role.name;

  return (
    <div className="flex min-h-screen bg-background text-foreground">
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:fixed focus:top-3 focus:left-3 focus:z-50 focus:rounded-md focus:bg-primary focus:px-3 focus:py-2 focus:text-sm focus:font-medium focus:text-primary-foreground"
      >
        {translate('app.skipToContent')}
      </a>

      {/* Desktop persistent sidebar */}
      <aside className="hidden w-[var(--sidebar-width)] shrink-0 flex-col border-r border-border bg-surface lg:flex">
        <div className="flex h-[var(--header-height)] items-center border-b border-border px-4">
          <Link
            to="/"
            className="flex items-center gap-2 font-semibold tracking-tight text-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
          >
            <span className="flex h-7 w-7 items-center justify-center rounded-md bg-primary text-xs font-bold text-primary-foreground">
              U
            </span>
            <span>{translate('app.name')}</span>
          </Link>
        </div>
        {sidebarNavigationContent}
      </aside>

      {/* Tablet / mobile slide-over sidebar */}
      {isMobileSidebarOpen ? (
        <div className="fixed inset-0 z-40 flex lg:hidden">
          <div
            aria-hidden="true"
            className="fixed inset-0 bg-foreground/40"
            onClick={() => setMobileSidebarOpen(false)}
          />
          <aside className="relative z-50 flex w-[var(--sidebar-width)] max-w-[85vw] flex-col border-r border-border bg-surface shadow-md">
            <div className="flex h-[var(--header-height)] items-center justify-between border-b border-border px-4">
              <span className="font-semibold tracking-tight">{translate('app.name')}</span>
              <Button
                variant="ghost"
                size="icon"
                aria-label={translate('shell.closeMenu')}
                onClick={() => setMobileSidebarOpen(false)}
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </Button>
            </div>
            {sidebarNavigationContent}
          </aside>
        </div>
      ) : null}

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex h-[var(--header-height)] items-center justify-between gap-3 border-b border-border bg-surface px-4 sm:px-6">
          <div className="flex items-center gap-3">
            <Button
              variant="ghost"
              size="icon"
              className="lg:hidden"
              aria-label={translate('shell.openMenu')}
              aria-expanded={isMobileSidebarOpen}
              onClick={() => setMobileSidebarOpen(true)}
            >
              <Menu className="h-5 w-5" aria-hidden="true" />
            </Button>

            {tenants.length > 1 ? (
              <DropdownMenu>
                <DropdownMenuTrigger asChild>
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={isSwitchingTenant}
                    aria-label={translate('shell.switchBusiness')}
                  >
                    <Building2 className="h-4 w-4 text-muted-foreground" aria-hidden="true" />
                    <span className="max-w-[12rem] truncate">
                      {tenant?.name ?? translate('shell.switchBusiness')}
                    </span>
                    <ChevronDown className="h-3.5 w-3.5 text-muted-foreground" aria-hidden="true" />
                  </Button>
                </DropdownMenuTrigger>
                <DropdownMenuContent align="start">
                  <DropdownMenuLabel>{translate('shell.switchBusiness')}</DropdownMenuLabel>
                  <DropdownMenuSeparator />
                  {tenants.map((tenantOption) => (
                    <DropdownMenuItem
                      key={tenantOption.id}
                      disabled={tenantOption.id === tenant?.id || isSwitchingTenant}
                      onSelect={() => void handleSwitchTenant(tenantOption.id)}
                    >
                      <span className="flex-1 truncate">{tenantOption.name}</span>
                      {tenantOption.id === tenant?.id ? (
                        <Badge variant="default">{translate('shell.currentBusiness')}</Badge>
                      ) : null}
                    </DropdownMenuItem>
                  ))}
                </DropdownMenuContent>
              </DropdownMenu>
            ) : tenant ? (
              <div className="flex items-center gap-2 text-sm font-medium text-foreground">
                <Building2 className="h-4 w-4 text-muted-foreground" aria-hidden="true" />
                <span>{tenant.name}</span>
              </div>
            ) : null}
          </div>

          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <Button variant="ghost" size="sm" aria-label={translate('shell.userMenuLabel')}>
                <span className="max-w-[11rem] truncate text-sm font-medium">
                  {displayName || translate('shell.userMenuLabel')}
                </span>
                {roleName ? <Badge variant="secondary">{roleName}</Badge> : null}
                <ChevronDown className="h-3.5 w-3.5 text-muted-foreground" aria-hidden="true" />
              </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-56">
              {(displayName || displayEmail) && (
                <>
                  <DropdownMenuLabel className="font-normal">
                    <div className="flex flex-col space-y-0.5">
                      {displayName ? (
                        <span className="truncate text-sm font-medium text-foreground">
                          {displayName}
                        </span>
                      ) : null}
                      {displayEmail ? (
                        <span className="truncate text-xs text-muted-foreground">
                          {displayEmail}
                        </span>
                      ) : null}
                    </div>
                  </DropdownMenuLabel>
                  <DropdownMenuSeparator />
                </>
              )}
              <DropdownMenuItem
                disabled={isSigningOut}
                onSelect={() => void handleSignOut()}
                className="text-destructive-fg focus:text-destructive-fg"
              >
                <LogOut className="h-4 w-4" aria-hidden="true" />
                <span>
                  {isSigningOut ? translate('auth.signingOut') : translate('auth.signOut')}
                </span>
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        </header>

        <main id="main-content" tabIndex={-1} className="flex-1 p-4 focus:outline-none sm:p-6">
          <div className="mx-auto max-w-6xl">
            <ErrorBoundary resetKey={currentPathname}>{children}</ErrorBoundary>
          </div>
        </main>
      </div>
    </div>
  );
}
