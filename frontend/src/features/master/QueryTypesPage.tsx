import { useTranslation } from 'react-i18next';
import { MasterListsScreen } from '@/features/master/MasterListsScreen';

/**
 * Admin page for master lists governed by QUERY_TYPES (such as inquiry statuses and query types).
 */
export function QueryTypesPage() {
  const { t: translate } = useTranslation();
  return (
    <MasterListsScreen
      pageCode="QUERY_TYPES"
      title={translate('master.pages.queryTypes.title')}
      subtitle={translate('master.pages.queryTypes.subtitle')}
    />
  );
}
