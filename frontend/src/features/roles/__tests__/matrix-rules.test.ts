import { describe, expect, it } from 'vitest';
import {
  buildMatrixDraft,
  grantAll,
  groupPages,
  isMatrixChanged,
  setRead,
  setWrite,
  toAccessRows,
} from '@/features/roles/matrix-rules';
import { SAMPLE_MANAGER_ROLE_DETAIL, SAMPLE_PAGES } from '@/mocks/fixtures';

const page = (code: string) => SAMPLE_PAGES.find((candidate) => candidate.code === code)!;

describe('matrix rules', () => {
  const draft = buildMatrixDraft(SAMPLE_PAGES, SAMPLE_MANAGER_ROLE_DETAIL.pages);

  it('builds a cell for every page, no access for a page the role does not list', () => {
    const partial = buildMatrixDraft(SAMPLE_PAGES, [
      { pageCode: 'LEADS', read: true, write: false },
    ]);
    expect(Object.keys(partial)).toHaveLength(SAMPLE_PAGES.length);
    expect(partial.LEADS).toEqual({ read: true, write: false });
    expect(partial.DASHBOARD).toEqual({ read: false, write: false });
  });

  it('turning Write on turns Read on', () => {
    const withoutRead = setRead(draft, page('LEAD_STATUSES'), false);
    expect(withoutRead.LEAD_STATUSES).toEqual({ read: false, write: false });
    expect(setWrite(withoutRead, page('LEAD_STATUSES'), true).LEAD_STATUSES).toEqual({
      read: true,
      write: true,
    });
  });

  it('turning Read off turns Write off, turning Read on keeps Write as it was', () => {
    expect(setRead(draft, page('LEADS'), false).LEADS).toEqual({ read: false, write: false });
    expect(setRead(draft, page('LEADS'), true).LEADS).toEqual({ read: true, write: true });
    expect(setWrite(draft, page('LEADS'), false).LEADS).toEqual({ read: true, write: false });
  });

  it('never changes an admin-only page', () => {
    expect(setRead(draft, page('USERS'), true)).toBe(draft);
    expect(setWrite(draft, page('ROLES_AND_ACCESS'), true)).toBe(draft);
    const everything = grantAll(draft, SAMPLE_PAGES, 'write');
    expect(everything.USERS).toEqual({ read: false, write: false });
    expect(everything.LEADS).toEqual({ read: true, write: true });
    expect(grantAll(draft, SAMPLE_PAGES, 'read').LEADS).toEqual({ read: true, write: true });
    expect(grantAll(draft, SAMPLE_PAGES, 'read').LEAD_STATUSES).toEqual({
      read: true,
      write: false,
    });
  });

  it('detects a change, and that switching Read off and on again does not bring Write back', () => {
    expect(isMatrixChanged(draft, SAMPLE_PAGES, SAMPLE_MANAGER_ROLE_DETAIL.pages)).toBe(false);
    const edited = setRead(draft, page('LEADS'), false);
    expect(isMatrixChanged(edited, SAMPLE_PAGES, SAMPLE_MANAGER_ROLE_DETAIL.pages)).toBe(true);
    const restored = setRead(edited, page('LEADS'), true);
    expect(restored.LEADS).toEqual({ read: true, write: false });
    expect(isMatrixChanged(restored, SAMPLE_PAGES, SAMPLE_MANAGER_ROLE_DETAIL.pages)).toBe(true);
  });

  it('sends every page, with no access for admin-only pages', () => {
    const rows = toAccessRows(draft, SAMPLE_PAGES);
    expect(rows).toHaveLength(SAMPLE_PAGES.length);
    expect(rows.find((row) => row.pageCode === 'USERS')).toEqual({
      pageCode: 'USERS',
      read: false,
      write: false,
    });
    expect(rows.find((row) => row.pageCode === 'LEADS')).toEqual({
      pageCode: 'LEADS',
      read: true,
      write: true,
    });
  });

  it('groups pages in registry order', () => {
    expect(groupPages(SAMPLE_PAGES).map((group) => group.groupCode)).toEqual([
      'CRM',
      'SUPPORT',
      'MESSAGING',
      'MASTER_DATA',
      'SETTINGS',
    ]);
  });
});
