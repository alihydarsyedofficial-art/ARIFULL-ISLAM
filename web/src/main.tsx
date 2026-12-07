import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './App';
import { checkAndApplyLiveUpdate } from './utils/liveSync';
import './styles.css';

function isBrowserExtensionError(source?: string, stack?: string): boolean {
  const hay = `${source || ''} ${stack || ''}`.toLowerCase();
  return (
    hay.includes('chrome-extension://') ||
    hay.includes('moz-extension://') ||
    hay.includes('safari-extension://') ||
    hay.includes('edge-extension://') ||
    hay.includes('share-modal.js')
  );
}

window.addEventListener('unhandledrejection', (event) => {
  const reason = event?.reason;
  if (reason && typeof reason === 'object' && 'name' in reason && reason.name === 'AbortError') {
    return;
  }
  const stack = reason && typeof reason === 'object' && 'stack' in reason ? String(reason.stack) : '';
  if (isBrowserExtensionError('', stack)) {
    event.preventDefault();
    return;
  }
  console.warn('[TRICK A4IF TUBE] Unhandled promise rejection:', reason);
});

window.addEventListener('error', (event) => {
  const msg = String(event?.message || '');
  const filename = String(event?.filename || '');
  const stack = event?.error?.stack ? String(event.error.stack) : '';
  if (msg.includes('ResizeObserver loop')) {
    return;
  }
  if (isBrowserExtensionError(filename, stack)) {
    event.preventDefault();
    return;
  }
  console.warn('[TRICK A4IF TUBE] Global runtime error:', msg);
});

interface BoundaryState {
  hasError: boolean;
  message: string;
}

class ErrorBoundary extends React.Component<{ children: React.ReactNode }, BoundaryState> {
  state: BoundaryState = { hasError: false, message: '' };

  static getDerivedStateFromError(error: Error): BoundaryState {
    return { hasError: true, message: error?.message || 'Unexpected rendering issue' };
  }

  componentDidCatch(error: Error) {
    console.error('[TRICK A4IF TUBE] ErrorBoundary caught:', error);
  }

  render() {
    if (this.state.hasError) {
      return (
        <div
          style={{
            padding: 24,
            color: '#fff',
            background: '#07070c',
            minHeight: '100vh',
            display: 'flex',
            flexDirection: 'column',
            gap: 12,
            alignItems: 'flex-start',
          }}
        >
          <h2 style={{ margin: 0 }}>TRICK A4IF TUBE — Safe Recovery</h2>
          <p style={{ margin: 0, color: '#a1a1b5' }}>{this.state.message}</p>
          <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
            <button
              type="button"
              className="icon-btn primary"
              onClick={() => this.setState({ hasError: false, message: '' })}
            >
              Resume App
            </button>
            <button
              type="button"
              className="icon-btn"
              onClick={() => window.location.reload()}
            >
              Reload Page
            </button>
          </div>
        </div>
      );
    }
    return this.props.children;
  }
}

const initApiBase =
  typeof window !== 'undefined' ? window.venomElectron?.apiBaseUrl || '' : '';
void checkAndApplyLiveUpdate(initApiBase, { autoReloadOnNewVersion: true });

const rootEl = document.getElementById('root');
if (rootEl) {
  ReactDOM.createRoot(rootEl).render(
    <React.StrictMode>
      <ErrorBoundary>
        <App />
      </ErrorBoundary>
    </React.StrictMode>,
  );
}
