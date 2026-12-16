import { Link } from '@tanstack/react-router';
import { ShieldAlert } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { EmptyState } from '@/components/kit/EmptyState';
import { Button } from '@/components/ui/button';
import { useMyAccessQuery, usePagesQuery } from '@/features/access/useAccess';
import { findFirstAccessibleEntry } from '@/features/access/navigation';

/**
 * 403 Forbidden page displayed when a user navigates to a route outside their role permissions.
 * The way out leads to the first screen the role can open, never to a page it cannot open.
 */
export function ForbiddenPage() {
  const { t: translate } = useTranslation();
  const myAccessQuery = useMyAccessQuery();
  const pagesQuery = usePagesQuery();

  const isResolved = !myAccessQuery.isLoading && !pagesQuery.isLoading;
  const firstEntry = findFirstAccessibleEntry(pagesQuery.data, myAccessQuery.data?.pages);

  let action = null;
  let description = translate('errors.forbiddenDescription');
  if (isResolved && firstEntry) {
    action = (
      <Button asChild variant="outline">
        <Link to={firstEntry.to}>
          {firstEntry.to === '/'
            ? translate('errors.backToDashboard')
            : translate('errors.goTo', { page: translate(firstEntry.labelKey) })}
        </Link>
      </Button>
    );
  } else if (isResolved) {
    description = `${description} ${translate('errors.noPagesAvailable')}`;
  }

  return (
    <EmptyState
      icon={ShieldAlert}
      title={translate('errors.forbiddenTitle')}
      description={description}
      action={action}
    />
  );
}
