import { PageHeader } from '@/components/kit/PageHeader';
import { useTranslation } from 'react-i18next';

/**
 * Temporary placeholder for the Roles and access screen until S6 implements the role matrix editor.
 */
export function RolesPagePlaceholder() {
  const { t: translate } = useTranslation();
  return <PageHeader title={translate('roles.title')} subtitle={translate('roles.subtitle')} />;
}
