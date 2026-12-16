import { PageHeader } from '@/components/kit/PageHeader';
import { useTranslation } from 'react-i18next';

/**
 * Temporary placeholder for the Users screen until S5 implements full member management.
 */
export function UsersPagePlaceholder() {
  const { t: translate } = useTranslation();
  return <PageHeader title={translate('users.title')} subtitle={translate('users.subtitle')} />;
}
