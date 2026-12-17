import { Navigate, Outlet, useRouterState, useSearch } from '@tanstack/react-router';
import { lazy, Suspense } from 'react';
import { AppShell } from '@/app/AppShell';
import { ErrorBoundary } from '@/components/kit/ErrorBoundary';
import { RequireAccess } from '@/components/kit/RequireAccess';
import { Skeleton } from '@/components/ui/skeleton';
import { useAuth } from '@/features/auth/useAuth';
import { LoginPage } from '@/features/auth/pages/LoginPage';
import { SelectBusinessPage } from '@/features/auth/pages/SelectBusinessPage';
import { DashboardPage } from '@/features/dashboard/DashboardPage';
import { isSafeInternalRedirectPath } from '@/lib/utils';

const LazyUsersPage = lazy(() =>
  import('@/features/users/UsersPage').then((module) => ({
    default: module.UsersPage,
  })),
);

const LazyRolesPage = lazy(() =>
  import('@/features/roles/RolesPage').then((module) => ({
    default: module.RolesPage,
  })),
);

const LazyRoleDetailPage = lazy(() =>
  import('@/features/roles/RoleDetailPage').then((module) => ({
    default: module.RoleDetailPage,
  })),
);

const LazyBusinessesPage = lazy(() =>
  import('@/features/businesses/BusinessesPage').then((module) => ({
    default: module.BusinessesPage,
  })),
);

const LazyBusinessDetailPage = lazy(() =>
  import('@/features/businesses/BusinessDetailPage').then((module) => ({
    default: module.BusinessDetailPage,
  })),
);

const LazyContactsPage = lazy(() =>
  import('@/features/contacts/ContactsPage').then((module) => ({
    default: module.ContactsPage,
  })),
);

const LazyQueryTypesPage = lazy(() =>
  import('@/features/master/QueryTypesPage').then((module) => ({
    default: module.QueryTypesPage,
  })),
);

const LazyFollowUpListsPage = lazy(() =>
  import('@/features/master/FollowUpListsPage').then((module) => ({
    default: module.FollowUpListsPage,
  })),
);

const LazyFollowUpsPage = lazy(() =>
  import('@/features/follow-ups/FollowUpsPage').then((module) => ({
    default: module.FollowUpsPage,
  })),
);

const LazyInquiriesPage = lazy(() =>
  import('@/features/inquiries/InquiriesPage').then((module) => ({
    default: module.InquiriesPage,
  })),
);

const LazyInquiryDetailPage = lazy(() =>
  import('@/features/inquiries/InquiryDetailPage').then((module) => ({
    default: module.InquiryDetailPage,
  })),
);

/**
 * Root layout wrapping all routes in an ErrorBoundary.
 */
export function RootRouteLayout() {
  return (
    <ErrorBoundary>
      <Outlet />
    </ErrorBoundary>
  );
}

/**
 * Fallback skeleton displayed while lazy-loaded route bundles resolve.
 */
export function RouteChunkFallback() {
  return (
    <div className="space-y-4">
      <Skeleton className="h-8 w-48" />
      <Skeleton className="h-40 w-full" />
    </div>
  );
}

/**
 * Route guard wrapping protected AppShell pages; redirects to /login or /select-business when needed.
 */
export function ProtectedShellLayout() {
  const { status } = useAuth();
  const pathname = useRouterState({ select: (state) => state.location.pathname });

  if (status === 'unauthenticated') {
    if (pathname === '/login') {
      return null;
    }
    const safeRedirect = isSafeInternalRedirectPath(pathname);
    return <Navigate to="/login" search={safeRedirect ? { redirect: safeRedirect } : {}} replace />;
  }

  if (status === 'tenant_selection_required') {
    if (pathname === '/select-business') {
      return null;
    }
    const safeRedirect = isSafeInternalRedirectPath(pathname);
    return (
      <Navigate
        to="/select-business"
        search={safeRedirect ? { redirect: safeRedirect } : {}}
        replace
      />
    );
  }

  return (
    <AppShell>
      <Outlet />
    </AppShell>
  );
}

/**
 * Guarded wrapper for /login so signed-in users without a pending join skip straight to their workspace.
 */
export function LoginRouteComponent() {
  const { status, hasPendingJoinToken } = useAuth();
  const searchParams = useSearch({ strict: false }) as { redirect?: string };
  const safeRedirectPath = isSafeInternalRedirectPath(searchParams.redirect);

  if (status === 'authenticated') {
    return <Navigate to={hasPendingJoinToken ? '/join' : (safeRedirectPath ?? '/')} replace />;
  }

  if (status === 'tenant_selection_required') {
    if (hasPendingJoinToken) {
      return <Navigate to="/join" replace />;
    }
    return (
      <Navigate
        to="/select-business"
        search={safeRedirectPath ? { redirect: safeRedirectPath } : {}}
        replace
      />
    );
  }

  return <LoginPage />;
}

/**
 * Guarded wrapper for /select-business ensuring only signed-in users can pick a tenant.
 */
export function SelectBusinessRouteComponent() {
  const { status } = useAuth();

  if (status === 'unauthenticated') {
    return <Navigate to="/login" replace />;
  }

  return <SelectBusinessPage />;
}

/**
 * Guarded Dashboard route wrapper.
 */
export function DashboardRouteComponent() {
  return (
    <RequireAccess pageCode="DASHBOARD">
      <DashboardPage />
    </RequireAccess>
  );
}

/**
 * Guarded, lazy-loaded Users route wrapper.
 */
export function UsersRouteComponent() {
  return (
    <RequireAccess pageCode="USERS">
      <Suspense fallback={<RouteChunkFallback />}>
        <LazyUsersPage />
      </Suspense>
    </RequireAccess>
  );
}

/**
 * Guarded, lazy-loaded Roles and access route wrapper.
 */
export function RolesRouteComponent() {
  return (
    <RequireAccess pageCode="ROLES_AND_ACCESS">
      <Suspense fallback={<RouteChunkFallback />}>
        <LazyRolesPage />
      </Suspense>
    </RequireAccess>
  );
}

/**
 * Guarded, lazy-loaded single-role (permission matrix) route wrapper.
 */
export function RoleDetailRouteComponent() {
  return (
    <RequireAccess pageCode="ROLES_AND_ACCESS">
      <Suspense fallback={<RouteChunkFallback />}>
        <LazyRoleDetailPage />
      </Suspense>
    </RequireAccess>
  );
}

/**
 * Guarded, lazy-loaded Businesses list route wrapper.
 */
export function BusinessesRouteComponent() {
  return (
    <RequireAccess pageCode="BUSINESSES">
      <Suspense fallback={<RouteChunkFallback />}>
        <LazyBusinessesPage />
      </Suspense>
    </RequireAccess>
  );
}

/**
 * Guarded, lazy-loaded Business detail route wrapper.
 */
export function BusinessDetailRouteComponent() {
  return (
    <RequireAccess pageCode="BUSINESSES">
      <Suspense fallback={<RouteChunkFallback />}>
        <LazyBusinessDetailPage />
      </Suspense>
    </RequireAccess>
  );
}

/**
 * Guarded, lazy-loaded Contacts list route wrapper.
 */
export function ContactsRouteComponent() {
  return (
    <RequireAccess pageCode="CONTACTS">
      <Suspense fallback={<RouteChunkFallback />}>
        <LazyContactsPage />
      </Suspense>
    </RequireAccess>
  );
}

/**
 * Guarded, lazy-loaded Query types master lists route wrapper.
 */
export function QueryTypesRouteComponent() {
  return (
    <RequireAccess pageCode="QUERY_TYPES">
      <Suspense fallback={<RouteChunkFallback />}>
        <LazyQueryTypesPage />
      </Suspense>
    </RequireAccess>
  );
}

/**
 * Guarded, lazy-loaded Follow-up lists master route wrapper.
 */
export function FollowUpListsRouteComponent() {
  return (
    <RequireAccess pageCode="FOLLOW_UP_LISTS">
      <Suspense fallback={<RouteChunkFallback />}>
        <LazyFollowUpListsPage />
      </Suspense>
    </RequireAccess>
  );
}

/**
 * Signed-in lazy route wrapper for the My follow-ups queue (available to all signed-in members without a PageCode).
 */
export function FollowUpsRouteComponent() {
  return (
    <Suspense fallback={<RouteChunkFallback />}>
      <LazyFollowUpsPage />
    </Suspense>
  );
}

/**
 * Guarded, lazy-loaded Inquiries list route wrapper.
 */
export function InquiriesRouteComponent() {
  return (
    <RequireAccess pageCode="INQUIRIES">
      <Suspense fallback={<RouteChunkFallback />}>
        <LazyInquiriesPage />
      </Suspense>
    </RequireAccess>
  );
}

/**
 * Guarded, lazy-loaded Inquiry detail route wrapper.
 */
export function InquiryDetailRouteComponent() {
  return (
    <RequireAccess pageCode="INQUIRIES">
      <Suspense fallback={<RouteChunkFallback />}>
        <LazyInquiryDetailPage />
      </Suspense>
    </RequireAccess>
  );
}
