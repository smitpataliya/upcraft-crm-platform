/// <reference types="node" />
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { createBusinessFormSchema } from '@/features/businesses/business-form-schema';
import { createContactFormSchema } from '@/features/contacts/contact-form-schema';

interface OpenApiPropertySchema {
  type?: string | string[];
  maxLength?: number;
}

interface OpenApiDocument {
  components: {
    schemas: Record<
      string,
      {
        properties?: Record<string, OpenApiPropertySchema>;
      }
    >;
  };
}

const FRONTEND_ROOT = path.resolve(import.meta.dirname, '../..');
const openApiDocument = JSON.parse(
  readFileSync(path.join(FRONTEND_ROOT, 'openapi/openapi.json'), 'utf8'),
) as OpenApiDocument;

const identityTranslate = (key: string): string => key;

/**
 * Generates a syntactically valid field value of the requested exact length for boundary checks.
 */
function buildValidValueOfLength(fieldName: string, targetLength: number): string {
  if (fieldName === 'email') {
    const localPart = 'a'.repeat(64);
    const domainPrefix = '@';
    const domainSuffix = '.example.com';
    const remaining = targetLength - localPart.length - domainPrefix.length - domainSuffix.length;
    const labels: string[] = [];
    let left = remaining;
    while (left > 0) {
      if (left <= 63) {
        labels.push('b'.repeat(left));
        left = 0;
      } else {
        labels.push('b'.repeat(62));
        left -= 63; // 62 chars + 1 dot
      }
    }
    const candidate = `${localPart}${domainPrefix}${labels.join('.')}${domainSuffix}`;
    expect(candidate.length).toBe(targetLength);
    return candidate;
  }
  if (fieldName === 'website' || fieldName === 'linkedinUrl') {
    const prefix = 'https://example.com/';
    const candidate = `${prefix}${'a'.repeat(targetLength - prefix.length)}`;
    expect(candidate.length).toBe(targetLength);
    return candidate;
  }
  return 'x'.repeat(targetLength);
}

/**
 * Extracts all string properties with an OpenAPI maxLength from a component schema.
 */
function getMaxLengthFields(schemaName: string): Array<[string, number]> {
  const properties = openApiDocument.components.schemas[schemaName]?.properties ?? {};
  return Object.entries(properties)
    .filter(([, schema]) => typeof schema.maxLength === 'number')
    .map(([fieldName, schema]) => [fieldName, schema.maxLength as number]);
}

describe('OpenAPI request maxLength boundaries (FC-1)', () => {
  const businessSchema = createBusinessFormSchema(identityTranslate);
  const contactSchema = createContactFormSchema(identityTranslate);

  const validBusinessBase = {
    name: 'Acme Industrial Ltd',
    website: '',
    email: '',
    phonePrimary: '',
    phoneSecondary: '',
    addressLine: '',
    city: '',
    state: '',
    country: '',
    industry: '',
    services: '',
    code: '',
    externalRef: '',
  };

  const validContactBase = {
    businessId: '11111111-1111-4111-8111-111111111111',
    fullName: 'Maya Patel',
    title: 'VP Procurement',
    email: '',
    phone: '',
    linkedinUrl: '',
    responsibility: 'Approves enterprise vendor contracts.',
    remarks: '',
    workingHoursStart: '',
    workingHoursEnd: '',
    active: true,
    emailUnsubscribed: false,
    traits: [],
  };

  it('enforces CreateBusinessRequestDTO and UpdateBusinessRequestDTO maxLength on every field', () => {
    const createLimits = getMaxLengthFields('CreateBusinessRequestDTO');
    const updateLimits = getMaxLengthFields('UpdateBusinessRequestDTO');
    expect(createLimits.length).toBeGreaterThan(0);
    expect(updateLimits).toEqual(createLimits);

    for (const [fieldName, maxLength] of createLimits) {
      const atLimit = businessSchema.safeParse({
        ...validBusinessBase,
        [fieldName]: buildValidValueOfLength(fieldName, maxLength),
      });
      expect(atLimit.success, `business.${fieldName} at limit (${maxLength})`).toBe(true);

      const overLimit = businessSchema.safeParse({
        ...validBusinessBase,
        [fieldName]: buildValidValueOfLength(fieldName, maxLength + 1),
      });
      expect(overLimit.success, `business.${fieldName} over limit (${maxLength + 1})`).toBe(false);
    }
  });

  it('enforces CreateContactRequestDTO and UpdateContactRequestDTO maxLength on every field', () => {
    const createLimits = getMaxLengthFields('CreateContactRequestDTO');
    const updateLimits = getMaxLengthFields('UpdateContactRequestDTO');
    expect(createLimits.length).toBeGreaterThan(0);
    expect(updateLimits).toEqual(createLimits);

    for (const [fieldName, maxLength] of createLimits) {
      const atLimit = contactSchema.safeParse({
        ...validContactBase,
        [fieldName]: buildValidValueOfLength(fieldName, maxLength),
      });
      expect(atLimit.success, `contact.${fieldName} at limit (${maxLength})`).toBe(true);

      const overLimit = contactSchema.safeParse({
        ...validContactBase,
        [fieldName]: buildValidValueOfLength(fieldName, maxLength + 1),
      });
      expect(overLimit.success, `contact.${fieldName} over limit (${maxLength + 1})`).toBe(false);
    }
  });
});
