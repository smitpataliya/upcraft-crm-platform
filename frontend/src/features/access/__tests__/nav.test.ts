import { describe, expect, it } from 'vitest';
import {
  buildVisibleNavigationGroups,
  findFirstAccessibleEntry,
} from '@/features/access/navigation';
import { SAMPLE_ACCESS_ADMIN, SAMPLE_ACCESS_STANDARD_USER, SAMPLE_PAGES } from '@/mocks/fixtures';

describe('buildVisibleNavigationGroups (F-8)', () => {
  it('gives the Admin every built page, grouped in the order of the page registry', () => {
    const groups = buildVisibleNavigationGroups(SAMPLE_PAGES, SAMPLE_ACCESS_ADMIN.pages);

    expect(groups.map((group) => group.groupCode)).toEqual(['CRM', 'SETTINGS']);
    expect(groups.flatMap((group) => group.entries.map((entry) => entry.pageCode))).toEqual([
      'DASHBOARD',
      'USERS',
      'ROLES_AND_ACCESS',
    ]);
  });

  it('leaves out pages the role cannot read (F-13)', () => {
    const groups = buildVisibleNavigationGroups(SAMPLE_PAGES, SAMPLE_ACCESS_STANDARD_USER.pages);

    expect(groups.flatMap((group) => group.entries.map((entry) => entry.pageCode))).toEqual([
      'DASHBOARD',
    ]);
  });

  it('never lists a page that has no screen yet, even when the role has full rights on it', () => {
    const groups = buildVisibleNavigationGroups(SAMPLE_PAGES, SAMPLE_ACCESS_ADMIN.pages);
    const codes = groups.flatMap((group) => group.entries.map((entry) => entry.pageCode));

    expect(codes).not.toContain('LEADS');
    expect(codes).not.toContain('SUPPORT_TICKETS');
  });

  it('treats write as including read, the same rule the route guard uses', () => {
    const groups = buildVisibleNavigationGroups(SAMPLE_PAGES, {
      USERS: { read: false, write: true },
    });

    expect(groups.flatMap((group) => group.entries.map((entry) => entry.pageCode))).toEqual([
      'USERS',
    ]);
  });

  it('returns nothing until both the registry and the rights have loaded', () => {
    expect(buildVisibleNavigationGroups(undefined, SAMPLE_ACCESS_ADMIN.pages)).toEqual([]);
    expect(buildVisibleNavigationGroups(SAMPLE_PAGES, undefined)).toEqual([]);
  });
});

describe('findFirstAccessibleEntry', () => {
  it('picks the first menu entry the role can read', () => {
    expect(
      findFirstAccessibleEntry(SAMPLE_PAGES, { USERS: { read: true, write: false } })?.pageCode,
    ).toBe('USERS');
  });

  it('returns null when the role can open no built page', () => {
    expect(
      findFirstAccessibleEntry(SAMPLE_PAGES, { LEADS: { read: true, write: true } }),
    ).toBeNull();
  });
});
