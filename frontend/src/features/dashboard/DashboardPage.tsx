import { Link } from '@tanstack/react-router';
import { LayoutDashboard, ShieldCheck, Users } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { PageHeader } from '@/components/kit/PageHeader';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { useAccess, useMyAccessQuery } from '@/features/access/useAccess';
import { useAuth } from '@/features/auth/useAuth';

/**
 * Honest Dashboard placeholder screen shown after sign-in until CRM modules are built.
 * Shows current business, role summary, and links to Users / Roles when permitted.
 */
export function DashboardPage() {
  const { t: translate } = useTranslation();
  const { tenant } = useAuth();
  const myAccessQuery = useMyAccessQuery();
  const usersAccess = useAccess('USERS');
  const rolesAccess = useAccess('ROLES_AND_ACCESS');

  const roleName = myAccessQuery.data?.role.name;

  return (
    <div className="space-y-6">
      <PageHeader
        title={translate('dashboard.title')}
        subtitle={translate('dashboard.subtitle', {
          tenantName: tenant?.name ?? translate('app.name'),
        })}
      />

      <Card>
        <CardHeader>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2.5">
              <span className="flex h-9 w-9 items-center justify-center rounded-md bg-primary-subtle text-primary-subtle-foreground">
                <LayoutDashboard className="h-4 w-4" aria-hidden="true" />
              </span>
              <div>
                <CardTitle>{translate('dashboard.placeholderTitle')}</CardTitle>
                <CardDescription className="mt-1">
                  {translate('dashboard.placeholderDescription')}
                </CardDescription>
              </div>
            </div>
            {roleName ? (
              <div className="flex items-center gap-2 text-xs text-muted-foreground">
                <span>{translate('dashboard.roleSummaryLabel')}:</span>
                <Badge variant="default">{roleName}</Badge>
              </div>
            ) : null}
          </div>
        </CardHeader>

        {(usersAccess.canRead || rolesAccess.canRead) && (
          <CardContent className="flex flex-wrap gap-3 border-t border-border pt-4">
            {usersAccess.canRead ? (
              <Button asChild variant="outline" size="sm">
                <Link to="/users">
                  <Users className="h-4 w-4" aria-hidden="true" />
                  <span>{translate('dashboard.manageUsersCta')}</span>
                </Link>
              </Button>
            ) : null}
            {rolesAccess.canRead ? (
              <Button asChild variant="outline" size="sm">
                <Link to="/roles">
                  <ShieldCheck className="h-4 w-4" aria-hidden="true" />
                  <span>{translate('dashboard.manageRolesCta')}</span>
                </Link>
              </Button>
            ) : null}
          </CardContent>
        )}
      </Card>
    </div>
  );
}
