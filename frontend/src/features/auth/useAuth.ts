import { createContext, useContext } from 'react';
import type { AuthSessionDTO, AuthSessionSnapshot } from '@/features/auth/auth-session';
import type { components } from '@/lib/api/schema.generated';

type LoginRequestDTO = components['schemas']['LoginRequestDTO'];

/**
 * Value provided by AuthContext to components inside the application.
 */
export interface AuthContextValue extends AuthSessionSnapshot {
  signIn: (credentials: LoginRequestDTO) => Promise<AuthSessionDTO>;
  selectTenant: (tenantId: string) => Promise<AuthSessionDTO>;
  signOut: () => Promise<void>;
  acceptInvitation: (token: string, password: string) => Promise<void>;
  acceptSignedInInvitation: (token: string) => Promise<void>;
  refreshSession: () => Promise<string | null>;
  setPendingJoinToken: (token: string | null) => void;
  getPendingJoinToken: () => string | null;
}

/**
 * React context holding the active in-memory auth session and actions.
 */
export const AuthContext = createContext<AuthContextValue | null>(null);

/**
 * Hook returning the active authentication context; throws if used outside AuthProvider.
 */
export function useAuth(): AuthContextValue {
  const authContext = useContext(AuthContext);
  if (!authContext) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return authContext;
}
