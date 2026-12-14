import { createBrowserRouter } from 'react-router';
import type { RouteObject } from 'react-router';
import { AuthCallbackPage } from '../features/auth/AuthCallbackPage';
import { ForPharmaciesPage } from '../features/info/ForPharmaciesPage';
import { NotFoundPage } from '../features/info/NotFoundPage';
import { PharmacyPage } from '../features/pharmacy/PharmacyPage';
import { SearchPage } from '../features/search/SearchPage';
import { Layout } from './Layout';
import { RouteError } from './RouteError';

export const routes: RouteObject[] = [
  {
    element: <Layout />,
    errorElement: <RouteError />,
    children: [
      { index: true, element: <SearchPage /> },
      { path: 'pharmacies/:pharmacyId', element: <PharmacyPage /> },
      { path: 'auth/callback', element: <AuthCallbackPage /> },
      { path: 'for-pharmacies', element: <ForPharmaciesPage /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];

export function createRouter() {
  return createBrowserRouter(routes);
}
