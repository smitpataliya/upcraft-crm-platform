import { useTranslation } from 'react-i18next';
import { MasterListsScreen } from '@/features/master/MasterListsScreen';

/**
 * Admin page for master lists governed by FOLLOW_UP_LISTS (modes, communication types, outcomes).
 */
export function FollowUpListsPage() {
  const { t: translate } = useTranslation();
  return (
    <MasterListsScreen
      pageCode="FOLLOW_UP_LISTS"
      title={translate('master.pages.followUpLists.title')}
      subtitle={translate('master.pages.followUpLists.subtitle')}
    />
  );
}
