import type { components } from '@/lib/api/schema.generated';

/**
 * Union type of fixed contact personality/working traits enforced by the backend.
 */
export type ContactTrait = components['schemas']['ContactResponseDTO']['traits'][number];

/**
 * Ordered list of the eight contact traits supported by the CRM.
 */
export const CONTACT_TRAITS: readonly ContactTrait[] = [
  'ANALYTICAL',
  'DECISIVE',
  'RELATIONSHIP_FOCUSED',
  'INNOVATIVE',
  'DETAIL_ORIENTED',
  'RESULTS_DRIVEN',
  'COLLABORATIVE',
  'RISK_TAKER',
];
