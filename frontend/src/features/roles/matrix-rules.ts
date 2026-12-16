import type { AccessPageResponseDTO } from '@/features/access/access-api';
import type { PageAccessResponseDTO } from '@/features/roles/roles-api';

/**
 * Read and write rights for one page while the matrix is being edited.
 */
export interface MatrixCell {
  read: boolean;
  write: boolean;
}

/**
 * The matrix being edited: one cell per page code.
 */
export type MatrixDraft = Record<string, MatrixCell>;

const NO_ACCESS: MatrixCell = { read: false, write: false };

/**
 * Builds the editable matrix from a role: every page of the registry gets a cell, pages the role
 * does not list get no access.
 */
export function buildMatrixDraft(
  registry: readonly AccessPageResponseDTO[],
  rolePages: readonly PageAccessResponseDTO[],
): MatrixDraft {
  const byCode = new Map(rolePages.map((row) => [row.pageCode, row]));
  const draft: MatrixDraft = {};
  for (const page of registry) {
    const row = byCode.get(page.code);
    draft[page.code] = row ? { read: row.read, write: row.write } : { ...NO_ACCESS };
  }
  return draft;
}

/**
 * Sets Read. Removing Read also removes Write (Write needs Read). Admin-only pages never change.
 */
export function setRead(
  draft: MatrixDraft,
  page: AccessPageResponseDTO,
  read: boolean,
): MatrixDraft {
  if (page.adminOnly) {
    return draft;
  }
  return {
    ...draft,
    [page.code]: { read, write: read ? (draft[page.code]?.write ?? false) : false },
  };
}

/**
 * Sets Write. Giving Write also gives Read. Admin-only pages never change.
 */
export function setWrite(
  draft: MatrixDraft,
  page: AccessPageResponseDTO,
  write: boolean,
): MatrixDraft {
  if (page.adminOnly) {
    return draft;
  }
  return {
    ...draft,
    [page.code]: { read: write ? true : (draft[page.code]?.read ?? false), write },
  };
}

/**
 * Gives Read to, or Read and Write to, every page that can be granted.
 */
export function grantAll(
  draft: MatrixDraft,
  registry: readonly AccessPageResponseDTO[],
  level: 'read' | 'write',
): MatrixDraft {
  const next: MatrixDraft = { ...draft };
  for (const page of registry) {
    if (!page.adminOnly) {
      next[page.code] =
        level === 'write'
          ? { read: true, write: true }
          : { read: true, write: next[page.code]?.write ?? false };
    }
  }
  return next;
}

/**
 * True when the draft differs from what the server holds.
 */
export function isMatrixChanged(
  draft: MatrixDraft,
  registry: readonly AccessPageResponseDTO[],
  rolePages: readonly PageAccessResponseDTO[],
): boolean {
  const saved = buildMatrixDraft(registry, rolePages);
  return registry.some((page) => {
    const wanted = draft[page.code] ?? NO_ACCESS;
    const stored = saved[page.code] ?? NO_ACCESS;
    return wanted.read !== stored.read || wanted.write !== stored.write;
  });
}

/**
 * Builds the PUT body rows: every page of the registry, so nothing is left to the server's default.
 */
export function toAccessRows(
  draft: MatrixDraft,
  registry: readonly AccessPageResponseDTO[],
): { pageCode: string; read: boolean; write: boolean }[] {
  return registry.map((page) => {
    const cell = page.adminOnly ? NO_ACCESS : (draft[page.code] ?? NO_ACCESS);
    return { pageCode: page.code, read: cell.read, write: cell.write };
  });
}

/**
 * Groups the registry by its group code, keeping the registry order.
 */
export function groupPages(
  registry: readonly AccessPageResponseDTO[],
): { groupCode: string; pages: AccessPageResponseDTO[] }[] {
  const groups = new Map<string, AccessPageResponseDTO[]>();
  for (const page of registry) {
    const existing = groups.get(page.group);
    if (existing) {
      existing.push(page);
    } else {
      groups.set(page.group, [page]);
    }
  }
  return [...groups.entries()].map(([groupCode, pages]) => ({ groupCode, pages }));
}
