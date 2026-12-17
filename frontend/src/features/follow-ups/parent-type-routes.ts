/**
 * Registry mapping server follow-up parentType values to their frontend detail route builders.
 * Left empty until parent modules (such as Inquiry or Lead detail screens) ship.
 */
export const PARENT_TYPE_ROUTES: Record<string, (parentId: string) => string> = {
  INQUIRY: (parentId) => `/inquiries/${parentId}`,
};

/**
 * Resolves a safe internal route path for a follow-up parent record when its module route is registered.
 */
export function resolveParentRecordRoute(parentType: string, parentId: string): string | null {
  if (!Object.prototype.hasOwnProperty.call(PARENT_TYPE_ROUTES, parentType)) {
    return null;
  }
  const routeBuilder = PARENT_TYPE_ROUTES[parentType];
  if (!routeBuilder) {
    return null;
  }
  const candidateRoute = routeBuilder(parentId);
  if (!candidateRoute.startsWith('/') || candidateRoute.startsWith('//')) {
    return null;
  }
  return candidateRoute;
}

/**
 * Formats an uppercase enum-like parentType token (for example "INQUIRY") into readable label text.
 */
export function formatParentTypeLabel(parentType: string): string {
  const cleanedLabel = parentType.trim().replaceAll('_', ' ').toLowerCase();
  if (!cleanedLabel) {
    return parentType;
  }
  return cleanedLabel.charAt(0).toUpperCase() + cleanedLabel.slice(1);
}
