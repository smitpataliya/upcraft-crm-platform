import { createRootRoute, createRoute, createRouter } from '@tanstack/react-router';
import { ForbiddenPage } from '@/app/ForbiddenPage';
import { NotFoundPage } from '@/app/NotFoundPage';
import {
  BusinessDetailRouteComponent,
  BusinessesRouteComponent,
  ContactsRouteComponent,
  DashboardRouteComponent,
  FollowUpListsRouteComponent,
  FollowUpsRouteComponent,
  InquiriesRouteComponent,
  InquiryDetailRouteComponent,
  LoginRouteComponent,
  ProtectedShellLayout,
  QueryTypesRouteComponent,
  RoleDetailRouteComponent,
  RolesRouteComponent,
  RootRouteLayout,
  SelectBusinessRouteComponent,
  UsersRouteComponent,
} from '@/app/RouteGuards';
import { AcceptInvitationPage } from '@/features/auth/pages/AcceptInvitationPage';
import { JoinPage } from '@/features/auth/pages/JoinPage';

const rootRoute = createRootRoute({
  component: RootRouteLayout,
  notFoundComponent: NotFoundPage,
});

const loginRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/login',
  validateSearch: (search: Record<string, unknown>): { redirect?: string } => ({
    redirect: typeof search.redirect === 'string' ? search.redirect : undefined,
  }),
  component: LoginRouteComponent,
});

const selectBusinessRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/select-business',
  validateSearch: (search: Record<string, unknown>): { redirect?: string } => ({
    redirect: typeof search.redirect === 'string' ? search.redirect : undefined,
  }),
  component: SelectBusinessRouteComponent,
});

const acceptInvitationRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/accept-invitation',
  component: AcceptInvitationPage,
});

const joinRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/join',
  component: JoinPage,
});

const protectedLayoutRoute = createRoute({
  getParentRoute: () => rootRoute,
  id: 'protected-shell',
  component: ProtectedShellLayout,
});

const dashboardRoute = createRoute({
  getParentRoute: () => protectedLayoutRoute,
  path: '/',
  component: DashboardRouteComponent,
});

const usersRoute = createRoute({
  getParentRoute: () => protectedLayoutRoute,
  path: '/users',
  component: UsersRouteComponent,
});

const rolesRoute = createRoute({
  getParentRoute: () => protectedLayoutRoute,
  path: '/roles',
  component: RolesRouteComponent,
});

const roleDetailRoute = createRoute({
  getParentRoute: () => protectedLayoutRoute,
  path: '/roles/$roleId',
  component: RoleDetailRouteComponent,
});

const businessesRoute = createRoute({
  getParentRoute: () => protectedLayoutRoute,
  path: '/businesses',
  component: BusinessesRouteComponent,
});

const businessDetailRoute = createRoute({
  getParentRoute: () => protectedLayoutRoute,
  path: '/businesses/$businessId',
  component: BusinessDetailRouteComponent,
});

const contactsRoute = createRoute({
  getParentRoute: () => protectedLayoutRoute,
  path: '/contacts',
  component: ContactsRouteComponent,
});

const queryTypesRoute = createRoute({
  getParentRoute: () => protectedLayoutRoute,
  path: '/master/query-types',
  component: QueryTypesRouteComponent,
});

const followUpListsRoute = createRoute({
  getParentRoute: () => protectedLayoutRoute,
  path: '/master/follow-up-lists',
  component: FollowUpListsRouteComponent,
});

const followUpsRoute = createRoute({
  getParentRoute: () => protectedLayoutRoute,
  path: '/follow-ups',
  validateSearch: (search: Record<string, unknown>): { bucket?: string; assigneeId?: string } => ({
    bucket: typeof search.bucket === 'string' ? search.bucket : undefined,
    assigneeId: typeof search.assigneeId === 'string' ? search.assigneeId : undefined,
  }),
  component: FollowUpsRouteComponent,
});

const inquiriesRoute = createRoute({
  getParentRoute: () => protectedLayoutRoute,
  path: '/inquiries',
  validateSearch: (
    search: Record<string, unknown>,
  ): {
    category?: string;
    status?: string;
    q?: string;
    assigneeId?: string;
    from?: string;
    to?: string;
    page?: string;
    size?: string;
    sortBy?: string;
    sortDirection?: string;
  } => ({
    category: typeof search.category === 'string' ? search.category : undefined,
    status: typeof search.status === 'string' ? search.status : undefined,
    q: typeof search.q === 'string' ? search.q : undefined,
    assigneeId: typeof search.assigneeId === 'string' ? search.assigneeId : undefined,
    from: typeof search.from === 'string' ? search.from : undefined,
    to: typeof search.to === 'string' ? search.to : undefined,
    page:
      typeof search.page === 'string' || typeof search.page === 'number'
        ? String(search.page)
        : undefined,
    size:
      typeof search.size === 'string' || typeof search.size === 'number'
        ? String(search.size)
        : undefined,
    sortBy: typeof search.sortBy === 'string' ? search.sortBy : undefined,
    sortDirection: typeof search.sortDirection === 'string' ? search.sortDirection : undefined,
  }),
  component: InquiriesRouteComponent,
});

const inquiryDetailRoute = createRoute({
  getParentRoute: () => protectedLayoutRoute,
  path: '/inquiries/$inquiryId',
  component: InquiryDetailRouteComponent,
});

const forbiddenRoute = createRoute({
  getParentRoute: () => protectedLayoutRoute,
  path: '/forbidden',
  component: ForbiddenPage,
});

const routeTree = rootRoute.addChildren([
  loginRoute,
  selectBusinessRoute,
  acceptInvitationRoute,
  joinRoute,
  protectedLayoutRoute.addChildren([
    dashboardRoute,
    inquiriesRoute,
    inquiryDetailRoute,
    businessesRoute,
    businessDetailRoute,
    contactsRoute,
    followUpsRoute,
    queryTypesRoute,
    followUpListsRoute,
    usersRoute,
    rolesRoute,
    roleDetailRoute,
    forbiddenRoute,
  ]),
]);

/**
 * Creates a TanStack Router instance (used directly by App and isolated integration tests).
 */
export function createAppRouter() {
  return createRouter({
    routeTree,
    defaultPreload: 'intent',
  });
}

/**
 * Default browser router instance.
 */
export const appRouter = createAppRouter();

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof appRouter;
  }
}
