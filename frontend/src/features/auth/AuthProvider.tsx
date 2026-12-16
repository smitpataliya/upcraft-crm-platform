import { useQueryClient } from '@tanstack/react-query';
import { useEffect, useMemo, useSyncExternalStore, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import {
  acceptNewUserInvitation,
  acceptSignedInUserInvitation,
  loginWithCredentials,
  logoutCurrentSession,
  selectBusinessTenant,
} from '@/features/auth/auth-api';
import { defaultAuthCoordinator, type AuthSessionDTO } from '@/features/auth/auth-session';
import { AuthContext, type AuthContextValue } from '@/features/auth/useAuth';
import type { components } from '@/lib/api/schema.generated';

type LoginRequestDTO = components['schemas']['LoginRequestDTO'];

/**
 * Props for AuthProvider.
 */
export interface AuthProviderProps {
  children: ReactNode;
  onSessionExpired?: () => void;
}

/**
 * Full-screen loading state shown during initial session bootstrap so protected or login views never flash.
 */
function WorkspaceBootstrapScreen() {
  const { t: translate } = useTranslation();

  return (
    <div
      role="status"
      aria-live="polite"
      className="flex min-h-screen flex-col items-center justify-center gap-3 bg-background px-6 text-foreground"
    >
      <div
        aria-hidden="true"
        className="h-8 w-8 animate-spin rounded-full border-2 border-border-strong border-t-primary"
      />
      <p className="text-sm font-medium text-muted-foreground">
        {translate('app.loadingWorkspace')}
      </p>
    </div>
  );
}

/**
 * Provides in-memory session state and auth actions across the application.
 * Bootstraps the session once via POST /api/v1/auth/refresh before rendering routes.
 */
export function AuthProvider({ children, onSessionExpired }: AuthProviderProps) {
  const queryClient = useQueryClient();
  const sessionSnapshot = useSyncExternalStore(
    defaultAuthCoordinator.subscribe,
    defaultAuthCoordinator.getSnapshot,
    defaultAuthCoordinator.getSnapshot,
  );

  useEffect(() => {
    defaultAuthCoordinator.registerCallbacks({
      onClearQueryCache: () => {
        queryClient.clear();
      },
      onSessionExpired,
    });
  }, [queryClient, onSessionExpired]);

  useEffect(() => {
    void defaultAuthCoordinator.bootstrapSession();
  }, []);

  const contextValue = useMemo<AuthContextValue>(
    () => ({
      ...sessionSnapshot,
      signIn: async (credentials: LoginRequestDTO): Promise<AuthSessionDTO> => {
        const session = await loginWithCredentials(credentials);
        defaultAuthCoordinator.applyAuthenticatedSession(session);
        return session;
      },
      selectTenant: async (tenantId: string): Promise<AuthSessionDTO> => {
        const session = await selectBusinessTenant({ tenantId });
        defaultAuthCoordinator.applySelectedTenantSession(session);
        return session;
      },
      signOut: async (): Promise<void> => {
        try {
          await logoutCurrentSession();
        } finally {
          defaultAuthCoordinator.clearSessionLocally();
        }
      },
      acceptInvitation: async (token: string, password: string): Promise<void> => {
        await acceptNewUserInvitation({ token, password });
      },
      acceptSignedInInvitation: async (token: string): Promise<void> => {
        await acceptSignedInUserInvitation({ token });
      },
      refreshSession: async (): Promise<string | null> => {
        return defaultAuthCoordinator.refreshSessionSingleFlight({ forceRefresh: true });
      },
      setPendingJoinToken: (token: string | null): void => {
        defaultAuthCoordinator.setPendingJoinToken(token);
      },
      getPendingJoinToken: (): string | null => {
        return defaultAuthCoordinator.getPendingJoinToken();
      },
    }),
    [sessionSnapshot],
  );

  if (sessionSnapshot.status === 'loading') {
    return <WorkspaceBootstrapScreen />;
  }

  return <AuthContext.Provider value={contextValue}>{children}</AuthContext.Provider>;
}
