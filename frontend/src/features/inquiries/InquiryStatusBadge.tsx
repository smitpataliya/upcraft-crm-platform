import { StatusBadge, type StatusBadgeTone } from '@/components/kit/StatusBadge';
import type { InquiryResponseDTO } from '@/features/inquiries/inquiries-api';

const CATEGORY_TO_TONE: Record<string, StatusBadgeTone> = {
  OPEN: 'neutral',
  ACTIVE: 'warning',
  CONVERTED: 'success',
  CLOSED: 'destructive',
};

/**
 * Props for InquiryStatusBadge.
 */
export interface InquiryStatusBadgeProps {
  status: InquiryResponseDTO['status'];
  className?: string;
}

/**
 * Renders an inquiry status using the server's semantic category (never inspecting labels)
 * paired with an icon and the plain-text server label.
 */
export function InquiryStatusBadge({ status, className }: InquiryStatusBadgeProps) {
  const normalizedCategory = status.category?.trim().toUpperCase() ?? '';
  const tone = CATEGORY_TO_TONE[normalizedCategory] ?? 'neutral';

  return <StatusBadge tone={tone} label={status.label} className={className} />;
}
