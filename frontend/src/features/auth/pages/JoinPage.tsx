import { Link, useNavigate } from '@tanstack/react-router';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { useAuth } from '@/features/auth/useAuth';
import { extractAndScrubFragmentToken } from '@/features/auth/invitation-fragment';

/**
 * Join page for an existing user accepting an invitation into an additional business.
 * Captures the fragment token in memory, scrubs the URL immediately, prompts sign-in if
 * unauthenticated, and submits POST /api/v1/auth/accept-invitation/signed-in once signed in.
 */
export function JoinPage() {
  const { t: translate } = useTranslation();
  const navigate = useNavigate();
  const {
    status,
    hasPendingJoinToken,
    setPendingJoinToken,
    getPendingJoinToken,
    acceptSignedInInvitation,
    refreshSession,
  } = useAuth();

  const [tokenChecked, setTokenChecked] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [joinError, setJoinError] = useState<unknown>(null);
  const attemptedTokenRef = useRef<string | null>(null);
  const isUnmountedRef = useRef<boolean>(false);

  useEffect(() => {
    isUnmountedRef.current = false;
    return () => {
      isUnmountedRef.current = true;
    };
  }, []);

  useEffect(() => {
    const extractedToken = extractAndScrubFragmentToken();
    if (extractedToken) {
      setPendingJoinToken(extractedToken);
    }
    setTokenChecked(true);
  }, [setPendingJoinToken]);

  const isSignedIn = status === 'authenticated' || status === 'tenant_selection_required';

  useEffect(() => {
    if (!tokenChecked || !isSignedIn) {
      return;
    }
    const token = getPendingJoinToken();
    if (!token || attemptedTokenRef.current === token) {
      return;
    }
    attemptedTokenRef.current = token;

    setIsSubmitting(true);
    setJoinError(null);

    void (async () => {
      try {
        await acceptSignedInInvitation(token);
        await refreshSession();
        setPendingJoinToken(null);
        if (!isUnmountedRef.current) {
          await navigate({ to: '/select-business', replace: true });
        }
      } catch (error) {
        setPendingJoinToken(null);
        if (!isUnmountedRef.current) {
          setJoinError(error);
          setIsSubmitting(false);
        }
      }
    })();
  }, [
    tokenChecked,
    isSignedIn,
    getPendingJoinToken,
    setPendingJoinToken,
    acceptSignedInInvitation,
    refreshSession,
    navigate,
  ]);

  return (
    <main className="flex min-h-screen items-center justify-center bg-background px-4 py-12">
      <div className="w-full max-w-md">
        <Card>
          <CardHeader>
            <CardTitle>{translate('auth.joinTitle')}</CardTitle>
            <CardDescription>{translate('auth.joinSubtitle')}</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            {joinError ? (
              <div className="space-y-4">
                <ProblemAlert error={joinError} />
                <Button asChild variant="outline" className="w-full">
                  <Link to="/">{translate('errors.backToDashboard')}</Link>
                </Button>
              </div>
            ) : !tokenChecked ? null : !hasPendingJoinToken && !isSubmitting ? (
              <div className="space-y-4">
                <ProblemAlert error={null} overrideMessage={translate('auth.joinTokenMissing')} />
                <Button asChild variant="outline" className="w-full">
                  <Link to="/login">{translate('auth.goToSignIn')}</Link>
                </Button>
              </div>
            ) : !isSignedIn ? (
              <div className="space-y-4">
                <p className="text-sm text-muted-foreground">
                  {translate('auth.joinSignInPrompt')}
                </p>
                <Button asChild className="w-full">
                  <Link to="/login" search={{ redirect: '/join' }}>
                    {translate('auth.joinSignInButton')}
                  </Link>
                </Button>
              </div>
            ) : (
              <p role="status" aria-live="polite" className="text-sm text-muted-foreground">
                {translate('auth.joining')}
              </p>
            )}
          </CardContent>
        </Card>
      </div>
    </main>
  );
}
