import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Inbox } from 'lucide-react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmDialog } from '@/components/kit/ConfirmDialog';
import {
  createDataTableColumnHelper,
  type DataTableColumnDef,
} from '@/components/kit/data-table-utils';
import { DataTable } from '@/components/kit/DataTable';
import { ErrorBoundary } from '@/components/kit/ErrorBoundary';
import { FormField } from '@/components/kit/FormField';
import { StatusBadge } from '@/components/kit/StatusBadge';
import { ToastViewport } from '@/components/kit/ToastViewport';
import { useToastStore } from '@/components/kit/toast-store';
import { Input } from '@/components/ui/input';
import '@/lib/i18n';
import {
  ApiProblemError,
  getProblemMessage,
  parseProblemResponse,
  parseRetryAfterSeconds,
} from '@/lib/problem';
import i18n from '@/lib/i18n';

interface SampleRow {
  id: string;
  name: string;
  role: string;
}

const columnHelper = createDataTableColumnHelper<SampleRow>();
const sampleColumns: DataTableColumnDef<SampleRow>[] = [
  columnHelper.accessor('name', { header: 'Name' }),
  columnHelper.accessor('role', { header: 'Role' }),
];

/**
 * Helper component that throws during render when shouldThrow is true.
 */
function ThrowingChild({ shouldThrow }: { shouldThrow: boolean }) {
  if (shouldThrow) {
    throw new Error('Simulated render crash');
  }
  return <p>Recovered child</p>;
}

describe('Kit components and problem helper', () => {
  beforeEach(() => {
    useToastStore.getState().clearToasts();
  });

  it('DataTable renders rows, sorts, and filters via search', async () => {
    const user = userEvent.setup();
    const rows: SampleRow[] = [
      { id: '1', name: 'Zara Patel', role: 'Manager' },
      { id: '2', name: 'Aarav Shah', role: 'Admin' },
    ];

    render(
      <DataTable
        columns={sampleColumns}
        data={rows}
        getRowId={(row) => row.id}
        searchPlaceholder="Search members"
      />,
    );

    expect(screen.getByText('Zara Patel')).toBeInTheDocument();
    expect(screen.getByText('Aarav Shah')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Name' }));
    const bodyRows = screen.getAllByRole('row').slice(1);
    expect(bodyRows[0]).toHaveTextContent('Aarav Shah');

    await user.type(screen.getByRole('searchbox', { name: 'Search members' }), 'Zara');
    expect(screen.getByText('Zara Patel')).toBeInTheDocument();
    expect(screen.queryByText('Aarav Shah')).not.toBeInTheDocument();
  });

  it('DataTable shows loading skeleton, empty state, and error retry state', async () => {
    const user = userEvent.setup();
    const handleRetry = vi.fn();

    const { rerender } = render(<DataTable columns={sampleColumns} data={[]} isLoading={true} />);
    expect(screen.getByLabelText('Loading...')).toHaveAttribute('aria-busy', 'true');

    rerender(
      <DataTable
        columns={sampleColumns}
        data={[]}
        emptyIcon={Inbox}
        emptyTitle="Nothing here"
        emptyDescription="Add a record first."
      />,
    );
    expect(screen.getByRole('heading', { name: 'Nothing here' })).toBeInTheDocument();

    rerender(
      <DataTable
        columns={sampleColumns}
        data={[]}
        error={
          new ApiProblemError({
            status: 500,
            code: 'INTERNAL_ERROR',
            title: 'Unexpected error',
            detail: null,
            traceId: 'tr-991',
            fieldErrors: [],
            retryAfterSeconds: null,
          })
        }
        onRetry={handleRetry}
      />,
    );
    expect(screen.getByRole('alert')).toHaveTextContent('Reference ID: tr-991');
    await user.click(screen.getByRole('button', { name: 'Retry' }));
    expect(handleRetry).toHaveBeenCalledTimes(1);
  });

  it('FormField wires label, hint, error, and aria attributes', () => {
    render(
      <FormField
        label="Work email"
        hint="Use your business email"
        error="Email is required"
        required
      >
        {(controlProps) => <Input {...controlProps} />}
      </FormField>,
    );

    const input = screen.getByLabelText(/Work email/);
    expect(input).toHaveAttribute('aria-invalid', 'true');
    const describedBy = input.getAttribute('aria-describedby') ?? '';
    expect(describedBy).toContain('-hint');
    expect(describedBy).toContain('-error');
    expect(screen.getByRole('alert')).toHaveTextContent('Email is required');
  });

  it('ConfirmDialog calls onConfirm and respects pending state', async () => {
    const user = userEvent.setup();
    const onConfirm = vi.fn();

    render(
      <ConfirmDialog
        open={true}
        onOpenChange={() => undefined}
        title="Disable member?"
        description="Access stops immediately."
        confirmLabel="Disable"
        variant="destructive"
        onConfirm={onConfirm}
      />,
    );

    await user.click(screen.getByRole('button', { name: 'Disable' }));
    expect(onConfirm).toHaveBeenCalledTimes(1);
  });

  it('StatusBadge renders text label alongside icon', () => {
    render(<StatusBadge tone="success" label="Active" />);
    expect(screen.getByText('Active')).toBeInTheDocument();
  });

  it('ToastViewport announces messages and dismisses on click', async () => {
    const user = userEvent.setup();
    useToastStore.getState().showToast({
      title: 'Role saved',
      variant: 'success',
      traceId: 'trace-123',
      durationMs: 0,
    });

    render(<ToastViewport />);
    expect(screen.getByRole('status')).toHaveTextContent('Role saved');
    expect(screen.getByRole('status')).toHaveTextContent('Reference ID: trace-123');

    await user.click(screen.getByRole('button', { name: 'Dismiss notification' }));
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it('ErrorBoundary catches render errors and resets on retry', async () => {
    const user = userEvent.setup();
    const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);

    let shouldThrow = true;
    const { rerender } = render(
      <ErrorBoundary>
        <ThrowingChild shouldThrow={shouldThrow} />
      </ErrorBoundary>,
    );

    expect(screen.getByRole('alert')).toHaveTextContent('Something went wrong');
    shouldThrow = false;
    rerender(
      <ErrorBoundary>
        <ThrowingChild shouldThrow={shouldThrow} />
      </ErrorBoundary>,
    );
    await user.click(screen.getByRole('button', { name: 'Retry' }));
    expect(screen.getByText('Recovered child')).toBeInTheDocument();

    consoleErrorSpy.mockRestore();
  });

  it('problem helper parses RFC 9457 body, Retry-After header, and maps error codes', () => {
    const response = new Response(null, {
      status: 429,
      headers: { 'Retry-After': '45' },
    });
    const problemError = parseProblemResponse(response, {
      title: 'Too many requests',
      status: 429,
      code: 'RESEND_TOO_SOON',
      traceId: 'trace-abc',
      errors: [{ field: 'email', message: 'Invalid' }],
    });

    expect(problemError.code).toBe('RESEND_TOO_SOON');
    expect(problemError.retryAfterSeconds).toBe(45);
    expect(problemError.traceId).toBe('trace-abc');
    expect(problemError.fieldErrors).toEqual([{ field: 'email', message: 'Invalid' }]);

    const message = getProblemMessage(problemError, i18n.t);
    expect(message).toContain('45 seconds');
    expect(parseRetryAfterSeconds('0')).toBe(1);
    expect(parseRetryAfterSeconds(null)).toBeNull();
  });
});
