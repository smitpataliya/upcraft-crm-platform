import { Link } from '@tanstack/react-router';
import { FileQuestion } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { EmptyState } from '@/components/kit/EmptyState';
import { Button } from '@/components/ui/button';

/**
 * 404 Not Found page for unknown routes inside the SPA.
 */
export function NotFoundPage() {
  const { t: translate } = useTranslation();

  return (
    <main className="flex min-h-[60vh] items-center justify-center p-6">
      <div className="w-full max-w-lg">
        <EmptyState
          icon={FileQuestion}
          title={translate('errors.notFoundTitle')}
          description={translate('errors.notFoundDescription')}
          action={
            <Button asChild variant="outline">
              <Link to="/">{translate('errors.backToDashboard')}</Link>
            </Button>
          }
        />
      </div>
    </main>
  );
}
