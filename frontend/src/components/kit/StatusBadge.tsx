import { Ban, CheckCircle2, Clock, Info } from 'lucide-react';
import type { ComponentType } from 'react';
import { Badge } from '@/components/ui/badge';

/**
 * Supported semantic tones for StatusBadge.
 */
export type StatusBadgeTone = 'success' | 'warning' | 'destructive' | 'neutral';

/**
 * Props for the StatusBadge component.
 */
export interface StatusBadgeProps {
  tone: StatusBadgeTone;
  label: string;
  className?: string;
}

const TONE_TO_BADGE_VARIANT: Record<
  StatusBadgeTone,
  'success' | 'warning' | 'destructive' | 'secondary'
> = {
  success: 'success',
  warning: 'warning',
  destructive: 'destructive',
  neutral: 'secondary',
};

const TONE_TO_ICON: Record<
  StatusBadgeTone,
  ComponentType<{ className?: string; 'aria-hidden'?: boolean }>
> = {
  success: CheckCircle2,
  warning: Clock,
  destructive: Ban,
  neutral: Info,
};

/**
 * Accessible status badge that pairs semantic colour tokens with both an icon and text label.
 */
export function StatusBadge({ tone, label, className }: StatusBadgeProps) {
  const IconComponent = TONE_TO_ICON[tone];
  return (
    <Badge variant={TONE_TO_BADGE_VARIANT[tone]} className={className}>
      <IconComponent className="h-3 w-3 shrink-0" aria-hidden={true} />
      <span>{label}</span>
    </Badge>
  );
}
