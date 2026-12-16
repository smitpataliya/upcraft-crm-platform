import { zodResolver } from '@hookform/resolvers/zod';
import { useNavigate, useSearch } from '@tanstack/react-router';
import { Eye, EyeOff, LockKeyhole } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { FormField } from '@/components/kit/FormField';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { useAuth } from '@/features/auth/useAuth';
import { loginFormSchema, type LoginFormValues } from '@/features/auth/auth-schemas';
import { applyProblemFieldErrors } from '@/lib/problem';
import { isSafeInternalRedirectPath } from '@/lib/utils';

const LOGIN_ALLOWED_FIELDS = new Set<string>(['email', 'password']);

/**
 * Public sign-in page handling email/password authentication, field validation errors,
 * 429 rate-limit messages, 403 NO_ACTIVE_BUSINESS guidance, and post-login redirects.
 */
export function LoginPage() {
  const { t: translate } = useTranslation();
  const navigate = useNavigate();
  const searchParams = useSearch({ strict: false }) as { redirect?: string };
  const { signIn, getPendingJoinToken } = useAuth();

  const [showPassword, setShowPassword] = useState(false);
  const [submitError, setSubmitError] = useState<unknown>(null);

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginFormSchema),
    defaultValues: {
      email: '',
      password: '',
    },
  });

  const safeRedirectPath = isSafeInternalRedirectPath(searchParams.redirect);

  async function onSubmit(formValues: LoginFormValues): Promise<void> {
    setSubmitError(null);
    try {
      const session = await signIn({
        email: formValues.email.trim(),
        password: formValues.password,
      });

      if (getPendingJoinToken()) {
        await navigate({ to: '/join', replace: true });
        return;
      }

      if (session.tenantSelectionRequired) {
        await navigate({
          to: '/select-business',
          search: safeRedirectPath ? { redirect: safeRedirectPath } : {},
          replace: true,
        });
        return;
      }

      await navigate({
        to: safeRedirectPath ?? '/',
        replace: true,
      });
    } catch (error) {
      if (!applyProblemFieldErrors(error, setError, LOGIN_ALLOWED_FIELDS)) {
        setSubmitError(error);
      }
    }
  }

  return (
    <main className="flex min-h-screen items-center justify-center bg-background px-4 py-12">
      <div className="w-full max-w-md space-y-6">
        <div className="flex items-center justify-center gap-2.5 text-foreground">
          <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-primary text-primary-foreground shadow-xs">
            <LockKeyhole className="h-4 w-4" aria-hidden="true" />
          </div>
          <span className="text-lg font-semibold tracking-tight">{translate('app.name')}</span>
        </div>

        <Card>
          <CardHeader>
            <CardTitle>{translate('auth.signInTitle')}</CardTitle>
            <CardDescription>{translate('auth.signInSubtitle')}</CardDescription>
          </CardHeader>
          <CardContent>
            <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
              <ProblemAlert error={submitError} />

              <FormField
                label={translate('auth.emailLabel')}
                error={errors.email?.message}
                required
              >
                {(controlProps) => (
                  <Input
                    {...controlProps}
                    {...register('email')}
                    type="email"
                    autoComplete="email"
                    placeholder={translate('auth.emailPlaceholder')}
                  />
                )}
              </FormField>

              <FormField
                label={translate('auth.passwordLabel')}
                error={errors.password?.message}
                required
              >
                {(controlProps) => (
                  <div className="relative">
                    <Input
                      {...controlProps}
                      {...register('password')}
                      type={showPassword ? 'text' : 'password'}
                      autoComplete="current-password"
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

              <Button type="submit" className="w-full" disabled={isSubmitting}>
                {isSubmitting ? translate('auth.signingIn') : translate('auth.signInButton')}
              </Button>
            </form>
          </CardContent>
        </Card>
      </div>
    </main>
  );
}
