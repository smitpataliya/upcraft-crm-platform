import { zodResolver } from '@hookform/resolvers/zod';
import { Link } from '@tanstack/react-router';
import { CheckCircle2, Eye, EyeOff } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { FormField } from '@/components/kit/FormField';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { useAuth } from '@/features/auth/useAuth';
import {
  acceptInvitationFormSchema,
  type AcceptInvitationFormValues,
} from '@/features/auth/auth-schemas';
import { extractAndScrubFragmentToken } from '@/features/auth/invitation-fragment';
import { applyProblemFieldErrors } from '@/lib/problem';

const PASSWORD_MINIMUM_LENGTH = 12;
const PASSWORD_STRONG_LENGTH = 16;
const ACCEPT_ALLOWED_FIELDS = new Set<string>(['password']);

/**
 * Evaluates password strength purely in memory without storing or logging the input.
 */
function evaluatePasswordStrength(passwordValue: string): 'weak' | 'fair' | 'strong' {
  if (passwordValue.length < PASSWORD_MINIMUM_LENGTH) {
    return 'weak';
  }
  const hasLower = /[a-z]/.test(passwordValue);
  const hasUpper = /[A-Z]/.test(passwordValue);
  const hasDigit = /\d/.test(passwordValue);
  const hasSymbol = /[^A-Za-z0-9]/.test(passwordValue);
  const categoryCount = [hasLower, hasUpper, hasDigit, hasSymbol].filter(Boolean).length;

  if (passwordValue.length >= PASSWORD_STRONG_LENGTH && categoryCount >= 3) {
    return 'strong';
  }
  if (categoryCount >= 3) {
    return 'strong';
  }
  if (categoryCount >= 2) {
    return 'fair';
  }
  return 'weak';
}

/**
 * Public invitation-acceptance page for new accounts.
 * Reads the single-use token from the URL fragment, scrubs the address bar immediately,
 * keeps the token strictly in memory, and lets the user set a 12-128 character password.
 */
export function AcceptInvitationPage() {
  const { t: translate } = useTranslation();
  const { acceptInvitation } = useAuth();

  const tokenRef = useRef<string | null>(null);
  const [hasToken, setHasToken] = useState<boolean>(false);
  const [tokenInitialized, setTokenInitialized] = useState<boolean>(false);
  const [isCompleted, setIsCompleted] = useState<boolean>(false);
  const [showPassword, setShowPassword] = useState<boolean>(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState<boolean>(false);
  const [submitError, setSubmitError] = useState<unknown>(null);

  useEffect(() => {
    if (!tokenRef.current) {
      const extracted = extractAndScrubFragmentToken();
      if (extracted) {
        tokenRef.current = extracted;
        setHasToken(true);
      }
    }
    setTokenInitialized(true);
  }, []);

  const {
    register,
    handleSubmit,
    watch,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<AcceptInvitationFormValues>({
    resolver: zodResolver(acceptInvitationFormSchema),
    defaultValues: {
      password: '',
      confirmPassword: '',
    },
  });

  const watchedPassword = watch('password');
  const strengthLevel = evaluatePasswordStrength(watchedPassword);
  const strengthLabelKey =
    strengthLevel === 'strong'
      ? 'auth.strengthStrong'
      : strengthLevel === 'fair'
        ? 'auth.strengthFair'
        : 'auth.strengthWeak';

  async function onSubmit(formValues: AcceptInvitationFormValues): Promise<void> {
    setSubmitError(null);
    const activeToken = tokenRef.current;
    if (!activeToken) {
      setSubmitError(null);
      setHasToken(false);
      return;
    }

    try {
      await acceptInvitation(activeToken, formValues.password);
      tokenRef.current = null;
      setIsCompleted(true);
    } catch (error) {
      applyProblemFieldErrors(error, setError, ACCEPT_ALLOWED_FIELDS);
      setSubmitError(error);
    }
  }

  return (
    <main className="flex min-h-screen items-center justify-center bg-background px-4 py-12">
      <div className="w-full max-w-md">
        <Card>
          <CardHeader>
            <CardTitle>
              {isCompleted
                ? translate('auth.acceptSuccessTitle')
                : translate('auth.acceptInvitationTitle')}
            </CardTitle>
            <CardDescription>
              {isCompleted
                ? translate('auth.acceptSuccessDescription')
                : translate('auth.acceptInvitationSubtitle')}
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            {isCompleted ? (
              <div className="space-y-4">
                <div
                  role="status"
                  className="flex items-center gap-2.5 rounded-md border border-success-border bg-success-bg px-3.5 py-2.5 text-sm text-success-fg"
                >
                  <CheckCircle2 className="h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>{translate('auth.acceptSuccessDescription')}</span>
                </div>
                <Button asChild className="w-full">
                  <Link to="/login">{translate('auth.goToSignIn')}</Link>
                </Button>
              </div>
            ) : tokenInitialized && !hasToken ? (
              <div className="space-y-4">
                <ProblemAlert
                  error={null}
                  overrideMessage={translate('problem.codes.INVALID_INVITATION')}
                />
                <Button asChild variant="outline" className="w-full">
                  <Link to="/login">{translate('auth.goToSignIn')}</Link>
                </Button>
              </div>
            ) : (
              <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
                <ProblemAlert error={submitError} />

                <FormField
                  label={translate('auth.newPasswordLabel')}
                  hint={translate('auth.passwordHint')}
                  error={errors.password?.message}
                  required
                >
                  {(controlProps) => (
                    <div className="relative">
                      <Input
                        {...controlProps}
                        {...register('password')}
                        type={showPassword ? 'text' : 'password'}
                        autoComplete="new-password"
                        className="pr-10"
                      />
                      <button
                        type="button"
                        onClick={() => setShowPassword((previous) => !previous)}
                        aria-label={
                          showPassword
                            ? translate('common.hidePassword')
                            : translate('common.showPassword')
                        }
                        aria-pressed={showPassword}
                        className="absolute top-1/2 right-2 -translate-y-1/2 rounded-sm p-1 text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring cursor-pointer"
                      >
                        {showPassword ? (
                          <EyeOff className="h-4 w-4" aria-hidden="true" />
                        ) : (
                          <Eye className="h-4 w-4" aria-hidden="true" />
                        )}
                      </button>
                    </div>
                  )}
                </FormField>

                {watchedPassword.length > 0 ? (
                  <p className="text-xs text-muted-foreground" aria-live="polite">
                    {translate('auth.strengthLabel')}:{' '}
                    <span className="font-medium text-foreground">
                      {translate(strengthLabelKey)}
                    </span>
                  </p>
                ) : null}

                <FormField
                  label={translate('auth.confirmPasswordLabel')}
                  error={errors.confirmPassword?.message}
                  required
                >
                  {(controlProps) => (
                    <div className="relative">
                      <Input
                        {...controlProps}
                        {...register('confirmPassword')}
                        type={showConfirmPassword ? 'text' : 'password'}
                        autoComplete="new-password"
                        className="pr-10"
                      />
                      <button
                        type="button"
                        onClick={() => setShowConfirmPassword((previous) => !previous)}
                        aria-label={
                          showConfirmPassword
                            ? translate('common.hidePassword')
                            : translate('common.showPassword')
                        }
                        aria-pressed={showConfirmPassword}
                        className="absolute top-1/2 right-2 -translate-y-1/2 rounded-sm p-1 text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring cursor-pointer"
                      >
                        {showConfirmPassword ? (
                          <EyeOff className="h-4 w-4" aria-hidden="true" />
                        ) : (
                          <Eye className="h-4 w-4" aria-hidden="true" />
                        )}
                      </button>
                    </div>
                  )}
                </FormField>

                <Button type="submit" className="w-full" disabled={isSubmitting}>
                  {isSubmitting
                    ? translate('auth.activatingAccount')
                    : translate('auth.activateAccountButton')}
                </Button>
              </form>
            )}
          </CardContent>
        </Card>
      </div>
    </main>
  );
}
