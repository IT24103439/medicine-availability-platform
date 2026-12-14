import { QueryClientProvider } from '@tanstack/react-query';
import { useState } from 'react';
import { RouterProvider } from 'react-router/dom';
import { AuthProvider } from '../features/auth/AuthProvider';
import { readAuthConfig } from '../features/auth/authConfig';
import { createUserManager } from '../features/auth/createUserManager';
import { createQueryClient } from './queryClient';
import { createRouter } from './router';

function createAuthManager() {
  const config = readAuthConfig(import.meta.env, window.location.origin);
  return config ? createUserManager(config) : null;
}

export function App() {
  const [authManager] = useState(createAuthManager);
  const [queryClient] = useState(createQueryClient);
  const [router] = useState(createRouter);

  return (
    <AuthProvider manager={authManager}>
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={router} />
      </QueryClientProvider>
    </AuthProvider>
  );
}
