import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import {
  createDataTableColumnHelper,
  type DataTableColumnDef,
} from '@/components/kit/data-table-utils';
import { DataTable } from '@/components/kit/DataTable';
import '@/lib/i18n';

interface PagingRow {
  id: string;
  name: string;
}

const columnHelper = createDataTableColumnHelper<PagingRow>();
const pagingColumns: DataTableColumnDef<PagingRow>[] = [
  columnHelper.accessor('name', { header: 'Name' }),
];

function buildRows(count: number): PagingRow[] {
  return Array.from({ length: count }, (_, index) => ({
    id: `row-${index}`,
    name: `row-${index}`,
  }));
}

describe('DataTable client-side paging', () => {
  it('moves back to the last existing page when the data shrinks while on a later page', async () => {
    const user = userEvent.setup();
    const { rerender } = render(
      <DataTable columns={pagingColumns} data={buildRows(30)} getRowId={(row) => row.id} />,
    );

    await user.click(screen.getByRole('button', { name: 'Next' }));
    expect(screen.queryByText('row-0')).not.toBeInTheDocument();

    rerender(<DataTable columns={pagingColumns} data={buildRows(3)} getRowId={(row) => row.id} />);

    expect(screen.getByText('row-0')).toBeInTheDocument();
    expect(screen.getByText('row-2')).toBeInTheDocument();
  });

  it('stays on the current page when a refetch keeps enough rows', async () => {
    const user = userEvent.setup();
    const { rerender } = render(
      <DataTable columns={pagingColumns} data={buildRows(30)} getRowId={(row) => row.id} />,
    );

    await user.click(screen.getByRole('button', { name: 'Next' }));
    rerender(<DataTable columns={pagingColumns} data={buildRows(28)} getRowId={(row) => row.id} />);

    expect(screen.getByText('row-25')).toBeInTheDocument();
    expect(screen.queryByText('row-0')).not.toBeInTheDocument();
  });
});
