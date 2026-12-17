import type { TFunction } from 'i18next';
import { z } from 'zod';
import { INQUIRY_FIELD_LIMITS } from '@/features/inquiries/inquiry-constants';

/**
 * Form field values for creating a manual inquiry.
 */
export interface CreateInquiryFormValues {
  requesterName: string;
  requesterEmail: string;
  requesterPhone: string;
  companyName: string;
  businessId: string;
  queryTypeItemId: string;
  subject: string;
  message: string;
}

/**
 * Form field values for editing an existing inquiry's editable fields.
 */
export interface EditInquiryFormValues {
  businessId: string;
  queryTypeItemId: string;
  companyName: string;
}

/**
 * Form field values for closing an inquiry.
 */
export interface CloseInquiryFormValues {
  reason: string;
}

/**
 * Builds the Zod validation schema for creating an inquiry, mirroring server field limits.
 */
export function createInquiryFormSchema(translate: TFunction) {
  return z.object({
    requesterName: z
      .string()
      .trim()
      .min(1, translate('inquiries.validation.requesterNameRequired'))
      .max(
        INQUIRY_FIELD_LIMITS.requesterNameMax,
        translate('inquiries.validation.requesterNameTooLong'),
      ),
    requesterEmail: z
      .string()
      .trim()
      .min(1, translate('inquiries.validation.requesterEmailRequired'))
      .max(
        INQUIRY_FIELD_LIMITS.requesterEmailMax,
        translate('inquiries.validation.requesterEmailTooLong'),
      )
      .email(translate('inquiries.validation.requesterEmailInvalid')),
    requesterPhone: z
      .string()
      .trim()
      .max(
        INQUIRY_FIELD_LIMITS.requesterPhoneMax,
        translate('inquiries.validation.requesterPhoneTooLong'),
      ),
    companyName: z
      .string()
      .trim()
      .max(
        INQUIRY_FIELD_LIMITS.companyNameMax,
        translate('inquiries.validation.companyNameTooLong'),
      ),
    businessId: z.string(),
    queryTypeItemId: z.string().trim().min(1, translate('inquiries.validation.queryTypeRequired')),
    subject: z
      .string()
      .trim()
      .min(1, translate('inquiries.validation.subjectRequired'))
      .max(INQUIRY_FIELD_LIMITS.subjectMax, translate('inquiries.validation.subjectTooLong')),
    message: z
      .string()
      .trim()
      .min(1, translate('inquiries.validation.messageRequired'))
      .max(INQUIRY_FIELD_LIMITS.messageMax, translate('inquiries.validation.messageTooLong')),
  });
}

/**
 * Builds the Zod validation schema for editing an inquiry (business link, query type, company).
 */
export function createEditInquiryFormSchema(translate: TFunction) {
  return z.object({
    businessId: z.string(),
    queryTypeItemId: z.string().trim().min(1, translate('inquiries.validation.queryTypeRequired')),
    companyName: z
      .string()
      .trim()
      .max(
        INQUIRY_FIELD_LIMITS.companyNameMax,
        translate('inquiries.validation.companyNameTooLong'),
      ),
  });
}

/**
 * Builds the Zod validation schema for closing an inquiry with a required reason (1..500 chars).
 */
export function createCloseInquiryFormSchema(translate: TFunction) {
  return z.object({
    reason: z
      .string()
      .trim()
      .min(1, translate('inquiries.validation.closeReasonRequired'))
      .max(
        INQUIRY_FIELD_LIMITS.closeReasonMax,
        translate('inquiries.validation.closeReasonTooLong'),
      ),
  });
}
