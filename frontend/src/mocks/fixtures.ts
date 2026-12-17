import type { FollowUpItem } from '@/features/follow-ups/follow-ups-api';
import type { components } from '@/lib/api/schema.generated';

type TenantSummaryDTO = components['schemas']['TenantSummaryResponseDTO'];
type AuthSessionDTO = components['schemas']['AuthSessionResponseDTO'];
type MeDTO = components['schemas']['MeResponseDTO'];
type MyAccessDTO = components['schemas']['MyAccessResponseDTO'];
type AccessPageDTO = components['schemas']['AccessPageResponseDTO'];
type MemberDTO = components['schemas']['MemberResponseDTO'];
type RoleSummaryDTO = components['schemas']['RoleSummaryResponseDTO'];
type RoleDetailDTO = components['schemas']['RoleDetailResponseDTO'];
type BusinessDTO = components['schemas']['BusinessResponseDTO'];
type BusinessSummaryDTO = components['schemas']['BusinessSummaryResponseDTO'];
type ContactDTO = components['schemas']['ContactResponseDTO'];
type MasterTypeDTO = components['schemas']['MasterTypeResponseDTO'];
type MasterItemDTO = components['schemas']['MasterItemResponseDTO'];
type InquiryDTO = components['schemas']['InquiryResponseDTO'];
type InquirySummaryDTO = components['schemas']['InquirySummaryResponseDTO'];
type NoteDTO = components['schemas']['NoteResponseDTO'];
type AssignmentDTO = components['schemas']['AssignmentResponseDTO'];
type CommunicationDTO = components['schemas']['CommunicationResponseDTO'];
type TimelineEventDTO = components['schemas']['TimelineEventResponseDTO'];

export type MyAccessFixture = MyAccessDTO;

export const TENANT_ALPHA: TenantSummaryDTO = {
  id: '11111111-1111-4111-8111-111111111111',
  name: 'Acme Industrial Ltd',
};

export const TENANT_BETA: TenantSummaryDTO = {
  id: '22222222-2222-4222-8222-222222222222',
  name: 'Northstar Logistics',
};

export const ADMIN_ROLE_ID = '33333333-3333-4333-8333-333333333333';
export const MANAGER_ROLE_ID = '44444444-4444-4444-8444-444444444444';
export const USER_ROLE_ID = '55555555-5555-4555-8555-555555555555';

export const SAMPLE_ME_ADMIN: MeDTO = {
  userId: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
  email: 'admin@acme.test',
  fullName: 'Priya Nair',
  tenant: TENANT_ALPHA,
};

export const SAMPLE_SESSION_SINGLE_TENANT: AuthSessionDTO = {
  accessToken: 'mock-access-token-1',
  tokenType: 'Bearer',
  expiresInSeconds: 900,
  tenant: TENANT_ALPHA,
  tenants: [TENANT_ALPHA],
  tenantSelectionRequired: false,
};

export const SAMPLE_SESSION_MULTI_TENANT_UNSELECTED: AuthSessionDTO = {
  accessToken: 'mock-access-token-preselect',
  tokenType: 'Bearer',
  expiresInSeconds: 900,
  tenant: null,
  tenants: [TENANT_ALPHA, TENANT_BETA],
  tenantSelectionRequired: true,
};

export const SAMPLE_SESSION_MULTI_TENANT_ALPHA: AuthSessionDTO = {
  accessToken: 'mock-access-token-alpha',
  tokenType: 'Bearer',
  expiresInSeconds: 900,
  tenant: TENANT_ALPHA,
  tenants: [TENANT_ALPHA, TENANT_BETA],
  tenantSelectionRequired: false,
};

export const SAMPLE_SESSION_MULTI_TENANT_BETA: AuthSessionDTO = {
  accessToken: 'mock-access-token-beta',
  tokenType: 'Bearer',
  expiresInSeconds: 900,
  tenant: TENANT_BETA,
  tenants: [TENANT_ALPHA, TENANT_BETA],
  tenantSelectionRequired: false,
};

export const SAMPLE_PAGES: AccessPageDTO[] = [
  {
    code: 'DASHBOARD',
    group: 'CRM',
    name: 'Dashboard',
    description: 'Summary figures and follow-ups due',
    adminOnly: false,
  },
  {
    code: 'LEADS',
    group: 'CRM',
    name: 'Leads',
    description: 'Qualified prospects being worked',
    adminOnly: false,
  },
  {
    code: 'SUPPORT_TICKETS',
    group: 'SUPPORT',
    name: 'Support tickets',
    description: 'Support requests and their handling',
    adminOnly: false,
  },
  {
    code: 'MESSAGE_TEMPLATES',
    group: 'MESSAGING',
    name: 'Message templates',
    description: 'Reusable message texts with variables',
    adminOnly: false,
  },
  {
    code: 'LEAD_STATUSES',
    group: 'MASTER_DATA',
    name: 'Lead statuses',
    description: 'Master list of lead statuses',
    adminOnly: false,
  },
  {
    code: 'USERS',
    group: 'SETTINGS',
    name: 'Users',
    description: 'Invite, change role and disable members',
    adminOnly: true,
  },
  {
    code: 'ROLES_AND_ACCESS',
    group: 'SETTINGS',
    name: 'Roles and access',
    description: 'Create roles and set read and write per page',
    adminOnly: true,
  },
  {
    code: 'BUSINESS_SETTINGS',
    group: 'SETTINGS',
    name: 'Business settings',
    description: 'Name, address and other settings of the business',
    adminOnly: false,
  },
];

export const SAMPLE_ACCESS_ADMIN: MyAccessDTO = {
  role: {
    id: ADMIN_ROLE_ID,
    name: 'ADMIN',
    system: true,
  },
  pages: {
    DASHBOARD: { read: true, write: true },
    LEADS: { read: true, write: true },
    SUPPORT_TICKETS: { read: true, write: true },
    MESSAGE_TEMPLATES: { read: true, write: true },
    LEAD_STATUSES: { read: true, write: true },
    USERS: { read: true, write: true },
    ROLES_AND_ACCESS: { read: true, write: true },
    BUSINESS_SETTINGS: { read: true, write: true },
  },
};

export const SAMPLE_ACCESS_STANDARD_USER: MyAccessDTO = {
  role: {
    id: USER_ROLE_ID,
    name: 'User',
    system: false,
  },
  pages: {
    DASHBOARD: { read: true, write: false },
    LEADS: { read: true, write: true },
    SUPPORT_TICKETS: { read: true, write: false },
    MESSAGE_TEMPLATES: { read: true, write: false },
    LEAD_STATUSES: { read: false, write: false },
    USERS: { read: false, write: false },
    ROLES_AND_ACCESS: { read: false, write: false },
    BUSINESS_SETTINGS: { read: false, write: false },
  },
};

export const SAMPLE_ACCESS_NO_PAGES: MyAccessDTO = {
  role: {
    id: USER_ROLE_ID,
    name: 'Restricted member',
    system: false,
  },
  pages: {},
};

export const SAMPLE_MEMBERS: MemberDTO[] = [
  {
    id: '66666666-6666-4666-8666-666666666661',
    email: 'admin@acme.test',
    fullName: 'Priya Nair',
    roleId: ADMIN_ROLE_ID,
    roleName: 'ADMIN',
    status: 'ACTIVE',
    invitationExpiresAt: null,
    lastLoginAt: '2026-12-16T04:00:00Z',
    version: 1,
  },
  {
    id: '66666666-6666-4666-8666-666666666662',
    email: 'newcomer@acme.test',
    fullName: null,
    roleId: USER_ROLE_ID,
    roleName: 'User',
    status: 'INVITED',
    invitationExpiresAt: '2026-12-19T04:00:00Z',
    lastLoginAt: null,
    version: 0,
  },
];

export const SAMPLE_ROLES: RoleSummaryDTO[] = [
  {
    id: ADMIN_ROLE_ID,
    name: 'ADMIN',
    description: 'Full access across the business',
    system: true,
    memberCount: 1,
    version: 1,
  },
  {
    id: MANAGER_ROLE_ID,
    name: 'Manager',
    description: 'Manages CRM pipeline and templates',
    system: false,
    memberCount: 0,
    version: 2,
  },
  {
    id: USER_ROLE_ID,
    name: 'User',
    description: 'Standard CRM team member',
    system: false,
    memberCount: 1,
    version: 1,
  },
];

export const SAMPLE_MANAGER_ROLE_DETAIL: RoleDetailDTO = {
  id: MANAGER_ROLE_ID,
  name: 'Manager',
  description: 'Manages CRM pipeline and templates',
  system: false,
  memberCount: 0,
  version: 2,
  pages: [
    { pageCode: 'DASHBOARD', read: true, write: true },
    { pageCode: 'LEADS', read: true, write: true },
    { pageCode: 'SUPPORT_TICKETS', read: true, write: false },
    { pageCode: 'MESSAGE_TEMPLATES', read: true, write: true },
    { pageCode: 'LEAD_STATUSES', read: true, write: false },
    { pageCode: 'USERS', read: false, write: false },
    { pageCode: 'ROLES_AND_ACCESS', read: false, write: false },
    { pageCode: 'BUSINESS_SETTINGS', read: true, write: false },
  ],
};

export const SAMPLE_PAGES_WITH_CRM: AccessPageDTO[] = [
  ...SAMPLE_PAGES,
  {
    code: 'BUSINESSES',
    group: 'CRM',
    name: 'Businesses',
    description: 'Customer businesses and accounts',
    adminOnly: false,
  },
  {
    code: 'CONTACTS',
    group: 'CRM',
    name: 'Contacts',
    description: 'People working at customer businesses',
    adminOnly: false,
  },
];

export const SAMPLE_ACCESS_CRM_ADMIN: MyAccessDTO = {
  role: {
    id: ADMIN_ROLE_ID,
    name: 'ADMIN',
    system: true,
  },
  pages: {
    ...SAMPLE_ACCESS_ADMIN.pages,
    BUSINESSES: { read: true, write: true },
    CONTACTS: { read: true, write: true },
  },
};

export const SAMPLE_ACCESS_CRM_READ_ONLY: MyAccessDTO = {
  role: {
    id: USER_ROLE_ID,
    name: 'Reader',
    system: false,
  },
  pages: {
    DASHBOARD: { read: true, write: false },
    LEADS: { read: false, write: false },
    SUPPORT_TICKETS: { read: false, write: false },
    MESSAGE_TEMPLATES: { read: false, write: false },
    LEAD_STATUSES: { read: false, write: false },
    USERS: { read: false, write: false },
    ROLES_AND_ACCESS: { read: false, write: false },
    BUSINESS_SETTINGS: { read: false, write: false },
    BUSINESSES: { read: true, write: false },
    CONTACTS: { read: true, write: false },
  },
};

export const BUSINESS_ACME_ID = '88888888-8888-4888-8888-888888888801';
export const BUSINESS_DORMANT_ID = '88888888-8888-4888-8888-888888888802';
export const CONTACT_MAYA_ID = '99999999-9999-4999-9999-999999999901';
export const CONTACT_ROHAN_ID = '99999999-9999-4999-9999-999999999902';

export const SAMPLE_BUSINESS_ACME: BusinessDTO = {
  id: BUSINESS_ACME_ID,
  name: 'Acme Industrial Ltd',
  website: 'https://acme.example.com',
  email: 'ops@acme.example.com',
  phonePrimary: '+91-22-4000-1000',
  phoneSecondary: '+91-22-4000-1001',
  addressLine: '42 Industrial Estate',
  city: 'Mumbai',
  state: 'Maharashtra',
  country: 'India',
  industry: 'Manufacturing',
  services: 'CNC machining and custom fabrication',
  code: 'ACME-01',
  externalRef: 'ERP-1001',
  active: true,
  createdAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-10T10:00:00Z',
  version: 1,
};

export const SAMPLE_BUSINESS_DORMANT: BusinessDTO = {
  id: BUSINESS_DORMANT_ID,
  name: 'Beta Dormant Inc',
  website: null,
  email: null,
  phonePrimary: null,
  phoneSecondary: null,
  addressLine: null,
  city: 'Pune',
  state: 'Maharashtra',
  country: 'India',
  industry: 'Logistics',
  services: null,
  code: 'BETA-02',
  externalRef: null,
  active: false,
  createdAt: '2026-12-02T10:00:00Z',
  updatedAt: '2026-12-11T10:00:00Z',
  version: 0,
};

export const SAMPLE_BUSINESSES: BusinessDTO[] = [SAMPLE_BUSINESS_ACME, SAMPLE_BUSINESS_DORMANT];

export const SAMPLE_BUSINESS_SUMMARY: BusinessSummaryDTO = {
  contactCount: 1,
};

export const SAMPLE_CONTACT_MAYA: ContactDTO = {
  id: CONTACT_MAYA_ID,
  businessId: BUSINESS_ACME_ID,
  businessName: 'Acme Industrial Ltd',
  fullName: 'Maya Patel',
  title: 'VP Procurement',
  email: 'maya.patel@acme.example.com',
  phone: '+91-98200-11111',
  linkedinUrl: 'https://linkedin.com/in/maya-patel',
  responsibility: 'Owns annual supplier contracts and SLA renewals.',
  remarks: 'Prefers morning calls.',
  workingHoursStart: '09:00',
  workingHoursEnd: '17:30',
  active: true,
  emailUnsubscribed: false,
  traits: ['ANALYTICAL', 'DECISIVE'],
  createdAt: '2026-12-03T10:00:00Z',
  updatedAt: '2026-12-12T10:00:00Z',
  version: 1,
};

export const SAMPLE_CONTACT_ROHAN: ContactDTO = {
  id: CONTACT_ROHAN_ID,
  businessId: BUSINESS_DORMANT_ID,
  businessName: 'Beta Dormant Inc',
  fullName: 'Rohan Shah',
  title: 'Operations Lead',
  email: 'rohan.shah@beta.example.com',
  phone: null,
  linkedinUrl: null,
  responsibility: 'Handles warehouse scheduling and carrier onboarding.',
  remarks: null,
  workingHoursStart: null,
  workingHoursEnd: null,
  active: false,
  emailUnsubscribed: true,
  traits: ['DETAIL_ORIENTED'],
  createdAt: '2026-12-04T10:00:00Z',
  updatedAt: '2026-12-13T10:00:00Z',
  version: 0,
};

export const SAMPLE_CONTACTS: ContactDTO[] = [SAMPLE_CONTACT_MAYA, SAMPLE_CONTACT_ROHAN];

export const SAMPLE_PAGES_WITH_MASTER: AccessPageDTO[] = [
  ...SAMPLE_PAGES_WITH_CRM,
  {
    code: 'QUERY_TYPES',
    group: 'MASTER_DATA',
    name: 'Query types',
    description: 'Master list of inquiry query types',
    adminOnly: false,
  },
  {
    code: 'FOLLOW_UP_LISTS',
    group: 'MASTER_DATA',
    name: 'Follow-up and communication lists',
    description: 'Follow-up modes and communication lists',
    adminOnly: false,
  },
];

export const SAMPLE_ACCESS_MASTER_ADMIN: MyAccessDTO = {
  ...SAMPLE_ACCESS_CRM_ADMIN,
  pages: {
    ...SAMPLE_ACCESS_CRM_ADMIN.pages,
    QUERY_TYPES: { read: true, write: true },
    FOLLOW_UP_LISTS: { read: true, write: true },
  },
};

export const SAMPLE_ACCESS_MASTER_READ_ONLY: MyAccessDTO = {
  ...SAMPLE_ACCESS_CRM_READ_ONLY,
  pages: {
    ...SAMPLE_ACCESS_CRM_READ_ONLY.pages,
    QUERY_TYPES: { read: true, write: false },
    FOLLOW_UP_LISTS: { read: true, write: false },
  },
};

export const SAMPLE_MASTER_TYPES: MasterTypeDTO[] = [
  {
    code: 'INQUIRY_STATUS',
    name: 'Inquiry statuses',
    categoryRequired: true,
    categories: ['OPEN', 'ACTIVE', 'CONVERTED', 'CLOSED'],
    supportsColor: true,
    pageCode: 'QUERY_TYPES',
    sortOrder: 10,
  },
  {
    code: 'INQUIRY_QUERY_TYPE',
    name: 'Inquiry query types',
    categoryRequired: false,
    categories: [],
    supportsColor: false,
    pageCode: 'QUERY_TYPES',
    sortOrder: 20,
  },
  {
    code: 'FOLLOW_UP_MODE',
    name: 'Follow-up modes',
    categoryRequired: true,
    categories: ['EMAIL', 'WHATSAPP', 'SMS', 'CALL', 'MEETING', 'VISIT'],
    supportsColor: false,
    pageCode: 'FOLLOW_UP_LISTS',
    sortOrder: 30,
  },
  {
    code: 'COMMUNICATION_TYPE',
    name: 'Communication types',
    categoryRequired: true,
    categories: ['EMAIL', 'WHATSAPP', 'SMS', 'CALL', 'MEETING', 'VISIT'],
    supportsColor: false,
    pageCode: 'FOLLOW_UP_LISTS',
    sortOrder: 40,
  },
  {
    code: 'COMMUNICATION_OUTCOME',
    name: 'Communication outcomes',
    categoryRequired: true,
    categories: ['POSITIVE', 'NEUTRAL', 'NEGATIVE'],
    supportsColor: false,
    pageCode: 'FOLLOW_UP_LISTS',
    sortOrder: 50,
  },
];

export const MASTER_STATUS_NEW_ID = 'aaaa1111-1111-4111-8111-111111111101';
export const MASTER_STATUS_ASSIGNED_ID = 'aaaa1111-1111-4111-8111-111111111102';
export const MASTER_STATUS_CUSTOM_ID = 'aaaa1111-1111-4111-8111-111111111103';
export const MASTER_STATUS_ARCHIVED_CUSTOM_ID = 'aaaa1111-1111-4111-8111-111111111104';

export const SAMPLE_MASTER_ITEMS_BY_TYPE: Record<string, MasterItemDTO[]> = {
  INQUIRY_STATUS: [
    {
      id: MASTER_STATUS_NEW_ID,
      typeCode: 'INQUIRY_STATUS',
      code: 'NEW',
      label: 'New',
      category: 'OPEN',
      color: '#2563EB',
      sortOrder: 10,
      system: true,
      active: true,
      createdAt: '2026-12-17T08:00:00Z',
      updatedAt: '2026-12-17T08:00:00Z',
      version: 0,
    },
    {
      id: MASTER_STATUS_ASSIGNED_ID,
      typeCode: 'INQUIRY_STATUS',
      code: 'ASSIGNED',
      label: 'Assigned',
      category: 'ACTIVE',
      color: '#7C3AED',
      sortOrder: 20,
      system: true,
      active: true,
      createdAt: '2026-12-17T08:00:00Z',
      updatedAt: '2026-12-17T08:00:00Z',
      version: 0,
    },
    {
      id: MASTER_STATUS_CUSTOM_ID,
      typeCode: 'INQUIRY_STATUS',
      code: 'QUALIFYING',
      label: 'Qualifying',
      category: 'ACTIVE',
      color: '#0EA5E9',
      sortOrder: 30,
      system: false,
      active: true,
      createdAt: '2026-12-17T08:05:00Z',
      updatedAt: '2026-12-17T08:05:00Z',
      version: 1,
    },
    {
      id: MASTER_STATUS_ARCHIVED_CUSTOM_ID,
      typeCode: 'INQUIRY_STATUS',
      code: 'PAUSED',
      label: 'Paused',
      category: 'ACTIVE',
      color: '#6B7280',
      sortOrder: 40,
      system: false,
      active: false,
      createdAt: '2026-12-17T08:06:00Z',
      updatedAt: '2026-12-17T08:06:00Z',
      version: 0,
    },
  ],
  INQUIRY_QUERY_TYPE: [
    {
      id: 'bbbb1111-1111-4111-8111-111111111101',
      typeCode: 'INQUIRY_QUERY_TYPE',
      code: 'GENERAL',
      label: 'General',
      category: null,
      color: null,
      sortOrder: 10,
      system: true,
      active: true,
      createdAt: '2026-12-17T08:00:00Z',
      updatedAt: '2026-12-17T08:00:00Z',
      version: 0,
    },
    {
      id: 'bbbb1111-1111-4111-8111-111111111102',
      typeCode: 'INQUIRY_QUERY_TYPE',
      code: 'PRICING',
      label: 'Pricing',
      category: null,
      color: null,
      sortOrder: 20,
      system: true,
      active: true,
      createdAt: '2026-12-17T08:00:00Z',
      updatedAt: '2026-12-17T08:00:00Z',
      version: 0,
    },
  ],
  FOLLOW_UP_MODE: [
    {
      id: 'cccc1111-1111-4111-8111-111111111101',
      typeCode: 'FOLLOW_UP_MODE',
      code: 'CALL',
      label: 'Call',
      category: 'CALL',
      color: null,
      sortOrder: 10,
      system: true,
      active: true,
      createdAt: '2026-12-17T08:00:00Z',
      updatedAt: '2026-12-17T08:00:00Z',
      version: 0,
    },
  ],
  COMMUNICATION_TYPE: [
    {
      id: 'dddd1111-1111-4111-8111-111111111101',
      typeCode: 'COMMUNICATION_TYPE',
      code: 'EMAIL',
      label: 'Email',
      category: 'EMAIL',
      color: null,
      sortOrder: 10,
      system: true,
      active: true,
      createdAt: '2026-12-17T08:00:00Z',
      updatedAt: '2026-12-17T08:00:00Z',
      version: 0,
    },
  ],
  COMMUNICATION_OUTCOME: [
    {
      id: 'eeee1111-1111-4111-8111-111111111101',
      typeCode: 'COMMUNICATION_OUTCOME',
      code: 'CONNECTED',
      label: 'Connected',
      category: 'POSITIVE',
      color: null,
      sortOrder: 10,
      system: true,
      active: true,
      createdAt: '2026-12-17T08:00:00Z',
      updatedAt: '2026-12-17T08:00:00Z',
      version: 0,
    },
  ],
};

export const SAMPLE_FOLLOW_UPS: FollowUpItem[] = [
  {
    id: 'ffff1111-1111-4111-8111-111111111101',
    parentType: 'INQUIRY',
    parentId: '99991111-1111-4111-8111-111111111101',
    subject: 'Confirm enterprise pricing quote',
    description: 'Walk through volume tier discounts before renewal deadline.',
    mode: {
      id: 'cccc1111-1111-4111-8111-111111111101',
      code: 'CALL',
      label: 'Call',
      active: true,
    },
    scheduledAt: '2026-12-15T09:30:00Z',
    followUpStatus: 'SCHEDULED',
    overdue: true,
    assigneeUserId: '66666666-6666-4666-8666-666666666661',
    outcome: null,
    completedAt: null,
    completedByUserId: null,
    completionNote: null,
    previousFollowUpId: null,
    contacts: [
      { id: '77771111-1111-4111-8111-111111111101', fullName: 'Aarav Mehta' },
      { id: '77771111-1111-4111-8111-111111111102', fullName: 'Divya Shah' },
      { id: '77771111-1111-4111-8111-111111111103', fullName: 'Rohan Joshi' },
    ],
    version: 0,
    createdAt: '2026-12-14T08:00:00Z',
  },
  {
    id: 'ffff1111-1111-4111-8111-111111111102',
    parentType: 'LEAD',
    parentId: '99991111-1111-4111-8111-111111111102',
    subject: 'Send revised onboarding checklist',
    description: null,
    mode: {
      id: 'cccc1111-1111-4111-8111-111111111102',
      code: 'EMAIL',
      label: 'Email',
      active: false,
    },
    scheduledAt: '2020-01-10T11:00:00Z',
    followUpStatus: 'SCHEDULED',
    overdue: false,
    assigneeUserId: '66666666-6666-4666-8666-666666666661',
    outcome: null,
    completedAt: null,
    completedByUserId: null,
    completionNote: null,
    previousFollowUpId: null,
    contacts: [{ id: '77771111-1111-4111-8111-111111111104', fullName: 'Kiran Patel' }],
    version: 1,
    createdAt: '2026-12-16T07:00:00Z',
  },
  {
    id: 'ffff1111-1111-4111-8111-111111111103',
    parentType: 'CUSTOM_RECORD',
    parentId: '99991111-1111-4111-8111-111111111103',
    subject: 'Quarterly compliance check-in',
    description: 'Confirm warehouse audit readiness.',
    mode: {
      id: 'cccc1111-1111-4111-8111-111111111103',
      code: 'MEETING',
      label: 'Meeting',
      active: true,
    },
    scheduledAt: '2030-01-20T14:00:00Z',
    followUpStatus: 'RESCHEDULED',
    overdue: false,
    assigneeUserId: '66666666-6666-4666-8666-666666666662',
    outcome: null,
    completedAt: null,
    completedByUserId: null,
    completionNote: null,
    previousFollowUpId: null,
    contacts: [],
    version: 0,
    createdAt: '2026-12-17T06:00:00Z',
  },
];

export const INQUIRY_ONE_ID = '99991111-1111-4111-8111-111111111101';
export const INQUIRY_TWO_ID = '99991111-1111-4111-8111-111111111102';
export const INQUIRY_CLOSED_ID = '99991111-1111-4111-8111-111111111103';
export const MASTER_STATUS_CLOSED_ID = 'aaaa1111-1111-4111-8111-111111111105';
export const MASTER_STATUS_CONVERTED_ID = 'aaaa1111-1111-4111-8111-111111111106';

export const SAMPLE_PAGES_WITH_INQUIRIES: AccessPageDTO[] = [
  ...SAMPLE_PAGES_WITH_CRM,
  {
    code: 'INQUIRIES',
    group: 'CRM',
    name: 'Inquiries',
    description: 'Incoming inquiries before they become leads',
    adminOnly: false,
  },
];

export const SAMPLE_ACCESS_INQUIRIES_ADMIN: MyAccessDTO = {
  ...SAMPLE_ACCESS_CRM_ADMIN,
  pages: {
    ...SAMPLE_ACCESS_CRM_ADMIN.pages,
    INQUIRIES: { read: true, write: true },
  },
};

export const SAMPLE_ACCESS_INQUIRIES_READ_ONLY: MyAccessDTO = {
  ...SAMPLE_ACCESS_CRM_READ_ONLY,
  pages: {
    ...SAMPLE_ACCESS_CRM_READ_ONLY.pages,
    INQUIRIES: { read: true, write: false },
  },
};

export const SAMPLE_INQUIRY_STATUS_ITEMS: MasterItemDTO[] = [
  ...SAMPLE_MASTER_ITEMS_BY_TYPE.INQUIRY_STATUS!,
  {
    id: MASTER_STATUS_CONVERTED_ID,
    typeCode: 'INQUIRY_STATUS',
    code: 'CONVERTED',
    label: 'Converted',
    category: 'CONVERTED',
    color: '#16A34A',
    sortOrder: 50,
    system: true,
    active: true,
    createdAt: '2026-12-17T08:00:00Z',
    updatedAt: '2026-12-17T08:00:00Z',
    version: 0,
  },
  {
    id: MASTER_STATUS_CLOSED_ID,
    typeCode: 'INQUIRY_STATUS',
    code: 'CLOSED',
    label: 'Closed',
    category: 'CLOSED',
    color: '#6B7280',
    sortOrder: 60,
    system: true,
    active: true,
    createdAt: '2026-12-17T08:00:00Z',
    updatedAt: '2026-12-17T08:00:00Z',
    version: 0,
  },
];

export const SAMPLE_INQUIRY_ONE: InquiryDTO = {
  id: INQUIRY_ONE_ID,
  number: 'INQ-000042',
  source: 'WEBSITE_API',
  requesterName: 'Neha Kapoor',
  requesterEmail: 'neha@northstar.test',
  requesterPhone: '+91-98000-00001',
  companyName: 'Northstar Traders',
  businessId: BUSINESS_ACME_ID,
  businessName: 'Acme Industrial Ltd',
  queryType: {
    id: 'bbbb1111-1111-4111-8111-111111111102',
    code: 'PRICING',
    label: 'Pricing',
  },
  status: {
    id: MASTER_STATUS_NEW_ID,
    code: 'NEW',
    label: 'New',
    category: 'OPEN',
  },
  subject: 'Bulk storefront pricing inquiry',
  message: 'Looking for an annual quote for 3 storefronts.\nPlease call after 2 PM.',
  closedAt: null,
  closedByUserId: null,
  closedReason: null,
  createdAt: '2026-12-17T09:00:00Z',
  updatedAt: '2026-12-17T09:00:00Z',
  version: 0,
};

export const SAMPLE_INQUIRY_TWO: InquiryDTO = {
  id: INQUIRY_TWO_ID,
  number: 'INQ-000041',
  source: 'MANUAL',
  requesterName: 'Vikram Rao',
  requesterEmail: 'vikram@beacon.test',
  requesterPhone: null,
  companyName: 'Beacon Works',
  businessId: null,
  businessName: null,
  queryType: {
    id: 'bbbb1111-1111-4111-8111-111111111101',
    code: 'GENERAL',
    label: 'General',
  },
  status: {
    id: MASTER_STATUS_ASSIGNED_ID,
    code: 'ASSIGNED',
    label: 'Assigned',
    category: 'ACTIVE',
  },
  subject: 'Custom integration timeline',
  message: 'Need ERP webhook support.',
  closedAt: null,
  closedByUserId: null,
  closedReason: null,
  createdAt: '2026-12-16T14:30:00Z',
  updatedAt: '2026-12-16T15:00:00Z',
  version: 1,
};

export const SAMPLE_INQUIRY_CLOSED: InquiryDTO = {
  id: INQUIRY_CLOSED_ID,
  number: 'INQ-000040',
  source: 'WEBSITE_API',
  requesterName: 'Sonal Desai',
  requesterEmail: 'sonal@closed.test',
  requesterPhone: null,
  companyName: null,
  businessId: null,
  businessName: null,
  queryType: {
    id: 'bbbb1111-1111-4111-8111-111111111101',
    code: 'GENERAL',
    label: 'General',
  },
  status: {
    id: MASTER_STATUS_CLOSED_ID,
    code: 'CLOSED',
    label: 'Closed',
    category: 'CLOSED',
  },
  subject: 'Duplicate test inquiry',
  message: 'Submitted twice by mistake.',
  closedAt: '2026-12-15T11:00:00Z',
  closedByUserId: '66666666-6666-4666-8666-666666666661',
  closedReason: 'Duplicate submission',
  createdAt: '2026-12-15T10:00:00Z',
  updatedAt: '2026-12-15T11:00:00Z',
  version: 2,
};

export const SAMPLE_INQUIRIES: InquiryDTO[] = [
  SAMPLE_INQUIRY_ONE,
  SAMPLE_INQUIRY_TWO,
  SAMPLE_INQUIRY_CLOSED,
];

export const SAMPLE_INQUIRY_SUMMARY: InquirySummaryDTO = {
  totalCount: 3,
  statusCounts: [
    {
      statusItemId: MASTER_STATUS_NEW_ID,
      code: 'NEW',
      label: 'New',
      category: 'OPEN',
      inquiryCount: 1,
    },
    {
      statusItemId: MASTER_STATUS_ASSIGNED_ID,
      code: 'ASSIGNED',
      label: 'Assigned',
      category: 'ACTIVE',
      inquiryCount: 1,
    },
    {
      statusItemId: MASTER_STATUS_CLOSED_ID,
      code: 'CLOSED',
      label: 'Closed',
      category: 'CLOSED',
      inquiryCount: 1,
    },
  ],
  categoryCounts: [
    { category: 'OPEN', inquiryCount: 1 },
    { category: 'ACTIVE', inquiryCount: 1 },
    { category: 'CLOSED', inquiryCount: 1 },
  ],
};

export const SAMPLE_INQUIRY_NOTES: NoteDTO[] = [
  {
    id: 'eeee2222-2222-4222-8222-222222222201',
    body: 'Confirmed budget range with finance contact.',
    createdBy: 'Priya Nair',
    createdAt: '2026-12-17T09:15:00Z',
  },
];

export const SAMPLE_INQUIRY_ASSIGNMENTS: AssignmentDTO[] = [
  {
    id: 'eeee3333-3333-4333-8333-333333333301',
    assigneeUserId: '66666666-6666-4666-8666-666666666661',
    createdBy: 'Priya Nair',
    createdAt: '2026-12-17T09:10:00Z',
  },
];

export const SAMPLE_INQUIRY_COMMUNICATIONS: CommunicationDTO[] = [
  {
    id: 'eeee4444-4444-4444-8444-444444444401',
    parentType: 'INQUIRY',
    parentId: INQUIRY_ONE_ID,
    type: {
      id: 'dddd1111-1111-4111-8111-111111111101',
      code: 'EMAIL',
      label: 'Email',
      active: true,
    },
    direction: 'INBOUND',
    subject: 'Initial pricing clarification',
    agenda: 'Confirm storefront count',
    startedAt: '2026-12-17T09:20:00Z',
    durationMinutes: 15,
    outcome: {
      id: 'eeee1111-1111-4111-8111-111111111101',
      code: 'CONNECTED',
      label: 'Connected',
      active: true,
    },
    comment: 'Sent follow-up deck.',
    loggedByUserId: '66666666-6666-4666-8666-666666666661',
    followUpId: null as unknown as string,
    contacts: [{ id: CONTACT_MAYA_ID, fullName: 'Maya Kulkarni' }],
    version: 0,
    createdAt: '2026-12-17T09:25:00Z',
  },
];

export const SAMPLE_INQUIRY_TIMELINE_EVENTS: TimelineEventDTO[] = [
  {
    id: 'eeee5555-5555-4555-8555-555555555502',
    eventType: 'NOTE_ADDED',
    summary: 'Added a note',
    referenceId: 'eeee2222-2222-4222-8222-222222222201',
    actorUserId: '66666666-6666-4666-8666-666666666661',
    occurredAt: '2026-12-17T09:15:00Z',
  },
  {
    id: 'eeee5555-5555-4555-8555-555555555501',
    eventType: 'INQUIRY_CREATED',
    summary: 'Inquiry created',
    referenceId: INQUIRY_ONE_ID,
    actorUserId: null,
    occurredAt: '2026-12-17T09:00:00Z',
  },
];
