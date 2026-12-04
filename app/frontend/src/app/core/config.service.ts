import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AppConfig } from './app-config';

/** Loads `/api/config` once, before the app renders (ADR-005 section 3.3). */
@Injectable({ providedIn: 'root' })
export class ConfigService {
  private readonly http = inject(HttpClient);

  readonly config = signal<AppConfig | null>(null);
  readonly failed = signal(false);

  readonly businessDate = computed(() => this.config()?.businessDate ?? null);
  readonly phase2 = computed(() => this.config()?.features.phase2 ?? false);
  readonly phase3 = computed(() => this.config()?.features.phase3 ?? false);

  /** Never rejects, so that bootstrap completes and the shell can show the full-page error. */
  async load(): Promise<void> {
    try {
      this.config.set(await firstValueFrom(this.http.get<AppConfig>('/api/config')));
      this.failed.set(false);
    } catch {
      this.config.set(null);
      this.failed.set(true);
    }
  }
}
