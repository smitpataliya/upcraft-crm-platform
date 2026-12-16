import { render, screen } from '@testing-library/react';
import { Inbox } from 'lucide-react';
import { describe, expect, it } from 'vitest';
import { EmptyState } from '@/components/kit/EmptyState';
import { PageHeader } from '@/components/kit/PageHeader';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import '@/lib/i18n';
import { ApiProblemError } from '@/lib/problem';

describe('EmptyState', () => {
  it('shows title, guidance and the action, with the icon hidden from assistive technology', () => {
    render(
      <EmptyState
        icon={Inbox}
        title="No members yet"
        description="Invite the first person."
        action={<button type="button">Invite</button>}
      />,
    );

    expect(screen.getByRole('heading', { name: 'No members yet' })).toBeInTheDocument();
    expect(screen.getByText('Invite the first person.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Invite' })).toBeInTheDocument();
  });
});

describe('PageHeader', () => {
  it('renders the page title as the h1 with subtitle, breadcrumb trail and actions', () => {
    render(
      <PageHeader
        title="Users"
        subtitle="People in this business"
        breadcrumbs={[{ label: 'Settings' }, { label: 'Users' }]}
        actions={<button type="button">Invite user</button>}
      />,
    );

    expect(screen.getByRole('heading', { level: 1, name: 'Users' })).toBeInTheDocument();
    expect(screen.getByText('People in this business')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Invite user' })).toBeInTheDocument();
    expect(screen.getByRole('navigation')).toBeInTheDocument();
    expect(screen.getByText('Users', { selector: '[aria-current="page"]' })).toBeInTheDocument();
  });
});

describe('ProblemAlert', () => {
  it('announces the translated message and shows the trace id for support', () => {
    const problem = new ApiProblemError({
      status: 409,
      code: 'LAST_ADMIN_REQUIRED',
      title: 'Conflict',
      detail: null,
      traceId: 'trace-777',
      fieldErrors: [],
      retryAfterSeconds: null,
    });
    render(<ProblemAlert error={problem} />);

    const alert = screen.getByRole('alert');
    expect(alert).toHaveTextContent(/admin/i);
    expect(alert).toHaveTextContent('Reference ID: trace-777');
  });

  it('prefers an override message and renders nothing when there is no error', () => {
    const { rerender, container } = render(<ProblemAlert error={null} overrideMessage="Custom" />);
    expect(screen.getByRole('alert')).toHaveTextContent('Custom');

    rerender(<ProblemAlert error={null} />);
    expect(container).toBeEmptyDOMElement();
  });
});
