import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { showToast } from '@/components/kit/toast-store';
import { useAuth } from '@/features/auth/useAuth';

/**
 * Signs out and, when the server could not confirm it, says so. The tab is always signed out
 * locally, but the HttpOnly refresh cookie can only be revoked by the server, so after a failed
 * request a reload may sign the person back in. Used by every Sign out button.
 */
export function useSignOut(): { signOutWithNotice: () => Promise<void>; isSigningOut: boolean } {
  const { t: translate } = useTranslation();
  const { signOut } = useAuth();
  const [isSigningOut, setIsSigningOut] = useState(false);

  async function signOutWithNotice(): Promise<void> {
    if (isSigningOut) {
      return;
    }
    setIsSigningOut(true);
    try {
      await signOut();
    } catch {
      showToast({
        title: translate('auth.signOutNotConfirmed'),
        variant: 'destructive',
      });
    } finally {
      setIsSigningOut(false);
    }
  }

  return { signOutWithNotice, isSigningOut };
}
