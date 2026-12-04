import { Routes } from '@angular/router';
import { phaseGuard } from './core/phase.guard';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'nowa-sprawa' },
  {
    path: 'nowa-sprawa',
    loadComponent: () => import('./features/new-case/new-case.page').then((m) => m.NewCasePage),
  },
  {
    path: 'sprawa/:id',
    loadComponent: () => import('./features/case/case.page').then((m) => m.CasePage),
  },
  {
    path: 'analityka',
    canActivate: [phaseGuard('phase2')],
    loadComponent: () => import('./features/analytics/analytics.page').then((m) => m.AnalyticsPage),
  },
  {
    path: 'statystyki',
    canActivate: [phaseGuard('phase3')],
    loadComponent: () => import('./features/stats/override-stats.page').then((m) => m.OverrideStatsPage),
  },
  { path: '**', redirectTo: 'nowa-sprawa' },
];
