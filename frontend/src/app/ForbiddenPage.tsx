import { Link } from '@tanstack/react-router';
import { ShieldAlert } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { EmptyState } from '@/components/kit/EmptyState';
import { Button } from '@/components/ui/button';

/**
 * 403 Forbidden page displayed when a user navigates to a route outside their role permissions.
 */
export function ForbiddenPage() {
  const { t: translate } = useTranslation();

  return (
    <EmptyState
      icon={ShieldAlert}
      title={translate('errors.forbiddenTitle')}
      description={translate('errors.forbiddenDescription')}
      action={
        <Button asChild variant="outline">
          <Link to="/">{translate('errors.backToDashboard')}</Link>
        </Button>
      }
    />
  );
}
