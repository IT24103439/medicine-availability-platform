import { createBrowserRouter } from 'react-router';
import type { RouteObject } from 'react-router';
import { AdminLocalitiesPage } from '../features/admin/AdminLocalitiesPage';
import { AdminMedicinesPage } from '../features/admin/AdminMedicinesPage';
import { AdminPharmaciesPage } from '../features/admin/AdminPharmaciesPage';
import { AdminReportsPage } from '../features/admin/AdminReportsPage';
import { AuthCallbackPage } from '../features/auth/AuthCallbackPage';
import { ForPharmaciesPage } from '../features/info/ForPharmaciesPage';
import { NotFoundPage } from '../features/info/NotFoundPage';
import { MyMedicinesPage } from '../features/availability/MyMedicinesPage';
import { MyPharmacyPage } from '../features/registration/MyPharmacyPage';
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
      { path: 'admin/pharmacies', element: <AdminPharmaciesPage /> },
      { path: 'admin/medicines', element: <AdminMedicinesPage /> },
      { path: 'admin/localities', element: <AdminLocalitiesPage /> },
      { path: 'admin/reports', element: <AdminReportsPage /> },
      { path: 'auth/callback', element: <AuthCallbackPage /> },
      { path: 'my-pharmacy', element: <MyPharmacyPage /> },
      { path: 'my-pharmacy/medicines', element: <MyMedicinesPage /> },
      { path: 'for-pharmacies', element: <ForPharmaciesPage /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];

export function createRouter() {
  return createBrowserRouter(routes);
}
