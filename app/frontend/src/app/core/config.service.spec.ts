import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AppConfig } from './app-config';
import { ConfigService } from './config.service';

const CONFIG: AppConfig = {
  businessDate: '2026-07-01',
  features: { phase2: true, phase3: false },
  limits: {
    descriptionMinComplaint: 10,
    descriptionMax: 2000,
    chatMessageMax: 2000,
    imageMaxBytes: 10485760,
    allowedFormats: ['image/jpeg', 'image/png', 'image/webp'],
  },
  equipmentCategories: [{ code: 'LAPTOP', label: 'Laptop' }],
  reasonCategories: { RETURN: [{ code: 'CHANGED_MIND', label: 'Zmiana decyzji' }] },
  stageLabels: { IMAGE: 'Analiza zdjęcia' },
  decisionLabels: { APPROVE: 'Zatwierdź' },
  nextStepLabels: { PROPOSAL_READY: 'Propozycja gotowa' },
};

describe('ConfigService', () => {
  let service: ConfigService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(ConfigService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('loads /api/config once and exposes it', async () => {
    const loading = service.load();
    http.expectOne('/api/config').flush(CONFIG);
    await loading;

    expect(service.config()).toEqual(CONFIG);
    expect(service.failed()).toBe(false);
    expect(service.businessDate()).toBe('2026-07-01');
    expect(service.phase2()).toBe(true);
    expect(service.phase3()).toBe(false);
  });

  it('on failure resolves (so the app can render the error) and flags failure', async () => {
    const loading = service.load();
    http.expectOne('/api/config').flush('x', { status: 500, statusText: 'Server Error' });
    await expect(loading).resolves.toBeUndefined();

    expect(service.config()).toBeNull();
    expect(service.failed()).toBe(true);
    expect(service.phase2()).toBe(false);
    expect(service.phase3()).toBe(false);
  });
});
