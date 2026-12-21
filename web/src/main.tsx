import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './App';
import { checkAndApplyLiveUpdate } from './utils/liveSync';
import { ErrorBoundary } from './components/ErrorBoundary';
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

const initApiBase =
  typeof window !== 'undefined' ? window.venomElectron?.apiBaseUrl || '' : '';
void checkAndApplyLiveUpdate(initApiBase, { autoReloadOnNewVersion: true });

const rootEl = document.getElementById('root');
if (rootEl) {
  ReactDOM.createRoot(rootEl).render(
    <React.StrictMode>
      <ErrorBoundary title="TRICK A4IF TUBE — Safe Recovery">
        <App />
      </ErrorBoundary>
    </React.StrictMode>,
  );
}
