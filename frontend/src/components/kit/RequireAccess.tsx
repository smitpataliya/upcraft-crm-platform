import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { ForbiddenPage } from '@/app/ForbiddenPage';
import { Skeleton } from '@/components/ui/skeleton';
import { useAccess } from '@/features/access/useAccess';

/**
 * Props for RequireAccess route guard component.
 */
export interface RequireAccessProps {
  pageCode: string;
  requireWrite?: boolean;
  children: ReactNode;
}

/**
 * Route-level access guard checking GET /api/v1/me/access before rendering protected screens.
 * Fails closed to the 403 ForbiddenPage when access is missing or denied.
 */
export function RequireAccess({ pageCode, requireWrite = false, children }: RequireAccessProps) {
  const { t: translate } = useTranslation();
  const { canRead, canWrite, isLoading } = useAccess(pageCode);

  if (isLoading) {
    return (
      <div aria-busy="true" aria-label={translate('common.loading')} className="space-y-4">
        <Skeleton className="h-8 w-48" />
        <Skeleton className="h-32 w-full" />
      </div>
    );
  }

  const isAllowed = requireWrite ? canWrite : canRead;
  if (!isAllowed) {
    return <ForbiddenPage />;
  }

  return <>{children}</>;
}
