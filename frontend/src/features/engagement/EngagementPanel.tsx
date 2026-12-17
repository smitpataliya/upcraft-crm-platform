import { useRef, useState, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { AssignmentsTab } from '@/features/engagement/AssignmentsTab';
import { CommunicationsTab } from '@/features/engagement/CommunicationsTab';
import { ENGAGEMENT_TABS, type EngagementTabKey } from '@/features/engagement/engagement-constants';
import { FollowUpsTab } from '@/features/engagement/FollowUpsTab';
import { NotesTab } from '@/features/engagement/NotesTab';
import { TimelineTab } from '@/features/engagement/TimelineTab';
import { cn } from '@/lib/utils';

/**
 * Props for EngagementPanel, designed for reuse across Inquiry, Lead, and Deal detail pages.
 */
export interface EngagementPanelProps {
  basePath: string;
  permissions: {
    canWrite: boolean;
  };
  isParentClosed?: boolean;
  onParentClosed?: () => void | Promise<void>;
}

/**
 * Reusable engagement panel hosting Notes, People, Follow-ups, Conversations, and Timeline tabs.
 */
export function EngagementPanel({
  basePath,
  permissions,
  isParentClosed = false,
  onParentClosed,
}: EngagementPanelProps) {
  const { t: translate } = useTranslation();
  const [activeTab, setActiveTab] = useState<EngagementTabKey>('notes');
  const [liveAnnouncement, setLiveAnnouncement] = useState('');
  const tabRefs = useRef<Partial<Record<EngagementTabKey, HTMLButtonElement | null>>>({});

  /**
   * Switches the active engagement tab and announces the change to screen readers.
   */
  function selectTab(nextTab: EngagementTabKey): void {
    setActiveTab(nextTab);
    setLiveAnnouncement(
      translate('engagement.tabLiveAnnouncement', {
        tab: translate(`engagement.tabs.${nextTab}`),
      }),
    );
  }

  /**
   * Implements WAI-ARIA tabs keyboard navigation (ArrowLeft, ArrowRight, Home, End).
   */
  function handleTabKeyDown(event: KeyboardEvent<HTMLButtonElement>, currentIndex: number): void {
    let nextIndex: number | null = null;
    if (event.key === 'ArrowRight') {
      nextIndex = (currentIndex + 1) % ENGAGEMENT_TABS.length;
    } else if (event.key === 'ArrowLeft') {
      nextIndex = (currentIndex - 1 + ENGAGEMENT_TABS.length) % ENGAGEMENT_TABS.length;
    } else if (event.key === 'Home') {
      nextIndex = 0;
    } else if (event.key === 'End') {
      nextIndex = ENGAGEMENT_TABS.length - 1;
    }
    if (nextIndex === null) {
      return;
    }
    event.preventDefault();
    const nextTab = ENGAGEMENT_TABS[nextIndex];
    if (!nextTab) {
      return;
    }
    selectTab(nextTab);
    tabRefs.current[nextTab]?.focus();
  }

  return (
    <Card>
      <CardHeader className="pb-3">
        <CardTitle className="text-base">{translate('engagement.panelHeading')}</CardTitle>
      </CardHeader>
      <CardContent className="space-y-4">
        <div
          role="tablist"
          aria-label={translate('engagement.tabsLabel')}
          className="flex flex-wrap gap-1 border-b border-border pb-2"
        >
          {ENGAGEMENT_TABS.map((tabKey, index) => {
            const isSelected = activeTab === tabKey;
            return (
              <button
                key={tabKey}
                ref={(element) => {
                  tabRefs.current[tabKey] = element;
                }}
                type="button"
                role="tab"
                id={`engagement-tab-${tabKey}`}
                aria-selected={isSelected}
                aria-controls={`engagement-panel-${tabKey}`}
                tabIndex={isSelected ? 0 : -1}
                onClick={() => selectTab(tabKey)}
                onKeyDown={(event) => handleTabKeyDown(event, index)}
                className={cn(
                  'rounded-md px-3 py-1.5 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring',
                  isSelected
                    ? 'bg-primary text-primary-foreground shadow-xs'
                    : 'text-muted-foreground hover:bg-surface-subtle hover:text-foreground',
                )}
              >
                {translate(`engagement.tabs.${tabKey}`)}
              </button>
            );
          })}
        </div>

        <div aria-live="polite" className="sr-only">
          {liveAnnouncement}
        </div>

        <div
          role="tabpanel"
          id={`engagement-panel-${activeTab}`}
          aria-labelledby={`engagement-tab-${activeTab}`}
        >
          {activeTab === 'notes' ? (
            <NotesTab
              basePath={basePath}
              canWrite={permissions.canWrite}
              isParentClosed={isParentClosed}
              onParentClosed={onParentClosed}
            />
          ) : null}
          {activeTab === 'people' ? (
            <AssignmentsTab
              basePath={basePath}
              canWrite={permissions.canWrite}
              isParentClosed={isParentClosed}
              onParentClosed={onParentClosed}
            />
          ) : null}
          {activeTab === 'followUps' ? (
            <FollowUpsTab
              basePath={basePath}
              canWrite={permissions.canWrite}
              isParentClosed={isParentClosed}
              onParentClosed={onParentClosed}
            />
          ) : null}
          {activeTab === 'conversations' ? (
            <CommunicationsTab
              basePath={basePath}
              canWrite={permissions.canWrite}
              isParentClosed={isParentClosed}
              onParentClosed={onParentClosed}
            />
          ) : null}
          {activeTab === 'timeline' ? <TimelineTab basePath={basePath} /> : null}
        </div>
      </CardContent>
    </Card>
  );
}
