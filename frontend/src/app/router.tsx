import { createRootRoute, createRoute, createRouter } from '@tanstack/react-router';
import { ForbiddenPage } from '@/app/ForbiddenPage';
import { NotFoundPage } from '@/app/NotFoundPage';
import {
  BusinessDetailRouteComponent,
  BusinessesRouteComponent,
  ContactsRouteComponent,
  DashboardRouteComponent,
  LoginRouteComponent,
  ProtectedShellLayout,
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
    businessesRoute,
    businessDetailRoute,
    contactsRoute,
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
