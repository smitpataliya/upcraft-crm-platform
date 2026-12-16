import { AlertTriangle } from 'lucide-react';
import type { ErrorInfo, ReactNode } from 'react';
import { Component } from 'react';
import { useTranslation } from 'react-i18next';
import { Button } from '@/components/ui/button';

/**
 * Props for the ErrorBoundary fallback presentation.
 */
interface ErrorBoundaryFallbackProps {
  onReset: () => void;
}

/**
 * Accessible fallback UI rendered when an ErrorBoundary catches a render exception.
 */
function ErrorBoundaryFallback({ onReset }: ErrorBoundaryFallbackProps) {
  const { t: translate } = useTranslation();

  return (
    <div
      role="alert"
      className="flex flex-col items-center justify-center rounded-lg border border-destructive-border bg-destructive-bg p-8 text-center text-destructive-fg"
    >
      <AlertTriangle className="h-6 w-6 shrink-0" aria-hidden="true" />
      <h2 className="mt-3 text-base font-semibold">{translate('common.unexpectedErrorTitle')}</h2>
      <p className="mt-1 max-w-md text-sm opacity-90">
        {translate('common.unexpectedErrorDescription')}
      </p>
      <Button variant="outline" size="sm" className="mt-4 bg-surface" onClick={onReset}>
        {translate('common.retry')}
      </Button>
    </div>
  );
}

/**
 * Props for ErrorBoundary.
 */
export interface ErrorBoundaryProps {
  children: ReactNode;
  fallback?: ReactNode;
  resetKey?: string;
}

interface ErrorBoundaryState {
  hasError: boolean;
}

/**
 * React error boundary isolating route and section render failures.
 * Implemented as a class component because React requires getDerivedStateFromError / componentDidCatch.
 */
export class ErrorBoundary extends Component<ErrorBoundaryProps, ErrorBoundaryState> {
  public state: ErrorBoundaryState = {
    hasError: false,
  };

  /**
   * Captures render errors into component state to display the fallback UI.
   */
  public static getDerivedStateFromError(): ErrorBoundaryState {
    return { hasError: true };
  }

  /**
   * React lifecycle hook invoked when a child component throws during render.
   */
  public componentDidCatch(_error: Error, _errorInfo: ErrorInfo): void {
    // Error UI is shown via state; no console logging in production code.
  }

  /**
   * Resets boundary state when navigation changes the resetKey.
   */
  public componentDidUpdate(previousProps: ErrorBoundaryProps): void {
    if (this.state.hasError && previousProps.resetKey !== this.props.resetKey) {
      this.setState({ hasError: false });
    }
  }

  private readonly handleReset = (): void => {
    this.setState({ hasError: false });
  };

  /**
   * Renders children or the fallback UI when an uncaught render error occurred.
   */
  public render(): ReactNode {
    if (this.state.hasError) {
      return this.props.fallback ?? <ErrorBoundaryFallback onReset={this.handleReset} />;
    }
    return this.props.children;
  }
}
