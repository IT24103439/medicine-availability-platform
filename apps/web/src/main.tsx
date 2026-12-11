import '@fontsource-variable/atkinson-hyperlegible-next';
import './shared/styles/tokens.css';
import './shared/styles/base.css';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './app/App';

async function start() {
  // Sample data is only available in the development server, never in a production build.
  if (import.meta.env.DEV && import.meta.env.MODE === 'sample') {
    const { installSampleApi } = await import('./dev/sampleApi');
    installSampleApi();
  }

  const container = document.getElementById('root');
  if (!container) {
    throw new Error('Root element not found');
  }
  createRoot(container).render(
    <StrictMode>
      <App />
    </StrictMode>,
  );
}

void start();
