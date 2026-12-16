import { render } from '@testing-library/react';
import { App } from '@/App';
import { createAppRouter } from '@/app/router';
import { defaultAuthCoordinator } from '@/features/auth/auth-session';
import { createAppQueryClient } from '@/lib/query-client';

/**
 * Renders the full Upcraft CRM App at a given initial URL with fresh QueryClient and Router instances.
 */
export function renderAppAtUrl(initialUrl: string) {
  window.history.replaceState(null, '', initialUrl);
  defaultAuthCoordinator.resetForTests('loading');
  const queryClient = createAppQueryClient();
  queryClient.setDefaultOptions({
    queries: {
      retry: false,
    },
  });
  const router = createAppRouter();
  const renderResult = render(<App queryClient={queryClient} router={router} />);
  return {
    ...renderResult,
    queryClient,
    router,
  };
}
