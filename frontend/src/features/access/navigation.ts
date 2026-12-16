import { BUILT_FEATURE_REGISTRY, isBuiltPageCode, type BuiltFeatureEntry } from '@/lib/permissions';

/**
 * One sidebar group: its code from GET /api/v1/pages and the built screens the caller may open.
 */
export interface NavigationGroup {
  groupCode: string;
  entries: BuiltFeatureEntry[];
}

type PageRights = Record<string, { read: boolean; write: boolean }>;

/**
 * Builds the sidebar from the page registry (GET /api/v1/pages) and the caller's rights
 * (GET /api/v1/me/access). A page appears only if a screen for it exists in this release and the
 * role can read it. Write includes read, the same rule the route guard uses.
 */
export function buildVisibleNavigationGroups(
  pages: { code: string; group: string }[] | undefined,
  rights: PageRights | undefined,
): NavigationGroup[] {
  if (!pages || !rights) {
    return [];
  }

  const entriesByGroup = new Map<string, BuiltFeatureEntry[]>();
  const orderedGroupCodes: string[] = [];

  for (const page of pages) {
    if (!isBuiltPageCode(page.code)) {
      continue;
    }
    const pageRights = rights[page.code];
    if (!(pageRights?.read || pageRights?.write)) {
      continue;
    }
    let groupEntries = entriesByGroup.get(page.group);
    if (!groupEntries) {
      groupEntries = [];
      entriesByGroup.set(page.group, groupEntries);
      orderedGroupCodes.push(page.group);
    }
    groupEntries.push(BUILT_FEATURE_REGISTRY[page.code]);
  }

  return orderedGroupCodes.map((groupCode) => ({
    groupCode,
    entries: entriesByGroup.get(groupCode) ?? [],
  }));
}

/**
 * The first screen in menu order the caller can open, or null when there is none.
 */
export function findFirstAccessibleEntry(
  pages: { code: string; group: string }[] | undefined,
  rights: PageRights | undefined,
): BuiltFeatureEntry | null {
  return buildVisibleNavigationGroups(pages, rights)[0]?.entries[0] ?? null;
}
