import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { ConfigService } from './config.service';

/** Allows the route only when the feature flag from /api/config is on; otherwise redirects. */
export function phaseGuard(phase: 'phase2' | 'phase3'): CanActivateFn {
  return () => {
    const config = inject(ConfigService);
    const enabled = phase === 'phase2' ? config.phase2() : config.phase3();
    return enabled || inject(Router).createUrlTree(['/nowa-sprawa']);
  };
}
