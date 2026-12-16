import { QueryClientProvider, type QueryClient } from '@tanstack/react-query';
import { RouterProvider } from '@tanstack/react-router';
import { useCallback, useMemo } from 'react';
import { appRouter, createAppRouter } from '@/app/router';
import { ToastViewport } from '@/components/kit/ToastViewport';
import { TooltipProvider } from '@/components/ui/tooltip';
import { AuthProvider } from '@/features/auth/AuthProvider';
import '@/lib/i18n';
import { createAppQueryClient } from '@/lib/query-client';
import { isSafeInternalRedirectPath } from '@/lib/utils';

const defaultQueryClient = createAppQueryClient();

/**
 * Props allowing tests to inject isolated QueryClient and Router instances.
 */
export interface AppProps {
  queryClient?: QueryClient;
  router?: ReturnType<typeof createAppRouter>;
}

/**
 * Root Upcraft CRM application wiring TanStack Query, AuthProvider, TooltipProvider,
 * ToastViewport, and TanStack Router.
 */
export function App({ queryClient, router }: AppProps = {}) {
  const activeQueryClient = useMemo(() => queryClient ?? defaultQueryClient, [queryClient]);
  const activeRouter = useMemo(() => router ?? appRouter, [router]);

  const handleSessionExpired = useCallback(() => {
    const safeRedirect = isSafeInternalRedirectPath(window.location.pathname);
    void activeRouter.navigate({
      to: '/login',
      search: safeRedirect ? { redirect: safeRedirect } : {},
      replace: true,
    });
  }, [activeRouter]);

  return (
    <QueryClientProvider client={activeQueryClient}>
      <TooltipProvider>
        <AuthProvider onSessionExpired={handleSessionExpired}>
          <RouterProvider router={activeRouter} />
          <ToastViewport />
        </AuthProvider>
      </TooltipProvider>
    </QueryClientProvider>
  );
}
