import type { components } from '@/lib/api/schema.generated';

type TenantSummaryDTO = components['schemas']['TenantSummaryResponseDTO'];
type AuthSessionDTO = components['schemas']['AuthSessionResponseDTO'];
type MeDTO = components['schemas']['MeResponseDTO'];
type MyAccessDTO = components['schemas']['MyAccessResponseDTO'];
type AccessPageDTO = components['schemas']['AccessPageResponseDTO'];
type MemberDTO = components['schemas']['MemberResponseDTO'];
type RoleSummaryDTO = components['schemas']['RoleSummaryResponseDTO'];
type RoleDetailDTO = components['schemas']['RoleDetailResponseDTO'];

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
