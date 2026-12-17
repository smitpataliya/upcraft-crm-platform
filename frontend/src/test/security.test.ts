/// <reference types="node" />
import { readdirSync, readFileSync, statSync } from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { queryKeys } from '@/lib/query-keys';

const FRONTEND_ROOT = path.resolve(import.meta.dirname, '../..');
const SOURCE_ROOT = path.join(FRONTEND_ROOT, 'src');

function listSourceFiles(directory: string): string[] {
  return readdirSync(directory).flatMap((entry) => {
    const fullPath = path.join(directory, entry);
    if (statSync(fullPath).isDirectory()) {
      return entry === '__tests__' ? [] : listSourceFiles(fullPath);
    }
    const isSource = /\.(ts|tsx)$/.test(entry) && !/\.test\.(ts|tsx)$/.test(entry);
    return isSource && entry !== 'schema.generated.ts' ? [fullPath] : [];
  });
}

const sourceFiles = listSourceFiles(SOURCE_ROOT).filter(
  (file) => !file.includes(`${path.sep}src${path.sep}test${path.sep}`),
);

function linesMatching(pattern: RegExp): string[] {
  const hits: string[] = [];
  for (const file of sourceFiles) {
    readFileSync(file, 'utf8')
      .split('\n')
      .forEach((line, index) => {
        if (pattern.test(line)) {
          const relativePath = path.relative(FRONTEND_ROOT, file).replace(/\\/g, '/');
          hits.push(`${relativePath}:${index + 1}: ${line.trim()}`);
        }
      });
  }
  return hits;
}

describe('Security rules for the frontend source (F-16)', () => {
  it('finds source files to check', () => {
    expect(sourceFiles.length).toBeGreaterThan(40);
  });

  it('never renders raw HTML or evaluates strings as code', () => {
    expect(linesMatching(/dangerouslySetInnerHTML|\.innerHTML\b|\beval\(|new Function\(/)).toEqual(
      [],
    );
  });

  it('leaves no console output behind (no token or secret can reach a log)', () => {
    expect(linesMatching(/\bconsole\./)).toEqual([]);
  });

  it('writes nothing to browser storage or cookies', () => {
    expect(linesMatching(/\b(localStorage|sessionStorage|indexedDB)\b|document\.cookie/)).toEqual(
      [],
    );
  });

  it('uses no `any` except the one documented column-definition default', () => {
    const hits = linesMatching(/[:<,=]\s*any\b|\bas\s+any\b/).filter(
      (line) => !line.includes('//') && !line.trim().includes('* '),
    );
    expect(hits).toEqual([
      'src/components/kit/data-table-utils.ts:45: export type DataTableColumnDef<TData extends RowData, TValue = any> = ColumnDef<',
    ]);
  });

  it('keeps tokens, passwords and email addresses out of query keys', () => {
    const everyKey = JSON.stringify([
      queryKeys.me(),
      queryKeys.myAccess(),
      queryKeys.pages(),
      queryKeys.members(),
      queryKeys.roles(),
      queryKeys.roleDetail('00000000-0000-4000-8000-000000000000'),
    ]);
    expect(everyKey).not.toMatch(/token|password|@/i);
    expect(linesMatching(/queryKey:.*(token|password|email)/i)).toEqual([]);
  });

  it('sets a strict Content-Security-Policy and a no-referrer policy in index.html', () => {
    const indexHtml = readFileSync(path.join(FRONTEND_ROOT, 'index.html'), 'utf8');
    const policy = /http-equiv="Content-Security-Policy"\s+content="([^"]+)"/.exec(indexHtml)?.[1];
    expect(policy).toBeDefined();
    expect(policy).toContain("default-src 'self'");
    expect(policy).toContain("script-src 'self'");
    expect(policy).toContain("object-src 'none'");
    expect(policy).toContain("base-uri 'self'");
    expect(policy).toContain("connect-src 'self'");
    expect(policy).not.toMatch(/unsafe-eval|script-src[^;]*unsafe-inline|\*/);
    expect(indexHtml).toContain('<meta name="referrer" content="no-referrer" />');
  });

  it('sets Referrer-Policy and nosniff on the dev server, and does not inline assets that the policy would block', () => {
    const viteConfig = readFileSync(path.join(FRONTEND_ROOT, 'vite.config.ts'), 'utf8');
    expect(viteConfig).toContain("'Referrer-Policy': 'no-referrer'");
    expect(viteConfig).toContain("'X-Content-Type-Options': 'nosniff'");
    expect(viteConfig).toMatch(/assetsInlineLimit:\s*0/);
  });
});
