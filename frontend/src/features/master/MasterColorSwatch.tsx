import { MASTER_COLOR_PATTERN } from '@/features/master/master-form-schema';

/**
 * Props for MasterColorSwatch.
 */
export interface MasterColorSwatchProps {
  color: string | null | undefined;
  emptyText?: string;
  showHex?: boolean;
}

/**
 * Renders a validated 6-digit hex colour swatch using an SVG fill attribute (no inline CSS styles).
 */
export function MasterColorSwatch({
  color,
  emptyText = '—',
  showHex = false,
}: MasterColorSwatchProps) {
  const trimmedColor = color?.trim() ?? '';
  if (!trimmedColor || !MASTER_COLOR_PATTERN.test(trimmedColor)) {
    return <span className="text-muted-foreground">{emptyText}</span>;
  }

  return (
    <span className="inline-flex items-center gap-2">
      <svg
        viewBox="0 0 16 16"
        className="h-4 w-4 shrink-0 rounded-sm border border-border"
        aria-hidden="true"
      >
        <rect width="16" height="16" rx="2" fill={trimmedColor} />
      </svg>
      {showHex ? <span className="font-mono text-xs text-foreground">{trimmedColor}</span> : null}
    </span>
  );
}
