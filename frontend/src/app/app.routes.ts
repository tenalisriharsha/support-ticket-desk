import { Routes } from '@angular/router';
import { authGuard, managerGuard } from './core/auth.guard';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'tickets' },
  {
    path: 'login',
    loadComponent: () => import('./features/auth/login/login').then((m) => m.Login),
  },
  {
    path: 'tickets',
    canActivate: [authGuard],
    loadChildren: () => import('./features/tickets/tickets.routes').then((m) => m.TICKETS_ROUTES),
  },
  {
    path: 'dashboard',
    canActivate: [authGuard, managerGuard],
    loadComponent: () => import('./features/dashboard/dashboard').then((m) => m.Dashboard),
  },
  {
    path: 'sla-settings',
    canActivate: [authGuard, managerGuard],
    loadComponent: () => import('./features/sla/sla-settings/sla-settings').then((m) => m.SlaSettings),
  },
  { path: '**', redirectTo: 'tickets' },
];
