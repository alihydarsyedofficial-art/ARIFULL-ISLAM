import React from 'react';

interface ErrorBoundaryProps {
  title?: string;
  children: React.ReactNode;
}

interface ErrorBoundaryState {
  hasError: boolean;
  message: string;
}

export class ErrorBoundary extends React.Component<ErrorBoundaryProps, ErrorBoundaryState> {
  state: ErrorBoundaryState = { hasError: false, message: '' };

  static getDerivedStateFromError(error: Error): ErrorBoundaryState {
    return { hasError: true, message: error?.message || 'Unexpected rendering issue' };
  }

  componentDidCatch(error: Error): void {
    console.error('[TRICK A4IF TUBE] ErrorBoundary caught:', error);
  }

  render(): React.ReactNode {
    if (this.state.hasError) {
      return (
        <div
          role="alert"
          style={{
            padding: 16,
            borderRadius: 12,
            background: '#14141f',
            border: '1px solid rgba(255,92,119,0.45)',
            color: '#f5f6ff',
            display: 'flex',
            flexDirection: 'column',
            gap: 10,
          }}
        >
          <strong style={{ fontSize: 14 }}>{this.props.title || 'Component Safe Recovery'}</strong>
          <span style={{ fontSize: 12, color: '#a8adc4' }}>{this.state.message}</span>
          <div style={{ display: 'flex', gap: 8 }}>
            <button
              type="button"
              className="icon-btn primary"
              onClick={() => this.setState({ hasError: false, message: '' })}
            >
              Retry
            </button>
            <button
              type="button"
              className="icon-btn"
              onClick={() => window.location.reload()}
            >
              Reload
            </button>
          </div>
        </div>
      );
    }
    return this.props.children;
  }
}
