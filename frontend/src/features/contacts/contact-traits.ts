import type { components } from '@/lib/api/schema.generated';

/**
 * Ordered list of the eight contact traits supported by the CRM.
 * Single source of truth shared by API types, form validation, and trait pickers.
 */
export const CONTACT_TRAITS = [
  'ANALYTICAL',
  'DECISIVE',
  'RELATIONSHIP_FOCUSED',
  'INNOVATIVE',
  'DETAIL_ORIENTED',
  'RESULTS_DRIVEN',
  'COLLABORATIVE',
  'RISK_TAKER',
] as const satisfies readonly components['schemas']['ContactResponseDTO']['traits'][number][];

/**
 * Union type of fixed contact personality/working traits enforced by the backend.
 */
export type ContactTrait = (typeof CONTACT_TRAITS)[number];

const KNOWN_CONTACT_TRAITS: ReadonlySet<string> = new Set(CONTACT_TRAITS);

/**
 * Checks whether a trait string received from the API is one of the known frontend traits.
 */
export function isKnownContactTrait(trait: string): trait is ContactTrait {
  return KNOWN_CONTACT_TRAITS.has(trait);
}
