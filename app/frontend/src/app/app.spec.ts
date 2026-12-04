import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { App } from './app';
import { routes } from './app.routes';
import { AppConfig } from './core/app-config';
import { ConfigService } from './core/config.service';

function config(phase2: boolean, phase3: boolean): AppConfig {
  return {
    businessDate: '2026-07-01',
    features: { phase2, phase3 },
    limits: {
      descriptionMinComplaint: 10,
      descriptionMax: 2000,
      chatMessageMax: 2000,
      imageMaxBytes: 10485760,
      allowedFormats: ['JPEG', 'PNG', 'WEBP'],
    },
    equipmentCategories: [],
    reasonCategories: {},
    stageLabels: {},
    decisionLabels: {},
    nextStepLabels: {},
  };
}

function stubConfig(value: AppConfig | null) {
  const cfg = signal(value);
  return {
    config: cfg,
    failed: signal(value === null),
    businessDate: () => cfg()?.businessDate ?? null,
    phase2: () => cfg()?.features.phase2 ?? false,
    phase3: () => cfg()?.features.phase3 ?? false,
  };
}

async function render(value: AppConfig | null) {
  TestBed.configureTestingModule({
    providers: [provideRouter(routes, withComponentInputBinding()), { provide: ConfigService, useValue: stubConfig(value) }],
  });
  const fixture = TestBed.createComponent(App);
  await fixture.whenStable();
  return fixture.nativeElement as HTMLElement;
}

describe('App shell', () => {
  it('shows logo, product name and the business date from the config', async () => {
    const el = await render(config(false, false));
    expect(el.querySelector('header img')?.getAttribute('src')).toBe('logo.svg');
    expect(el.querySelector('header')?.textContent).toContain('Hardware Service Decision Copilot');
    expect(el.querySelector('header')?.textContent).toContain('Data biznesowa: 2026-07-01');
  });

  it('always shows Nowa sprawa', async () => {
    const el = await render(config(false, false));
    expect(el.querySelector('nav')?.textContent).toContain('Nowa sprawa');
  });

  it('hides Analityka and Statystyki when phases 2 and 3 are disabled', async () => {
    const nav = (await render(config(false, false))).querySelector('nav')?.textContent ?? '';
    expect(nav).not.toContain('Analityka');
    expect(nav).not.toContain('Statystyki zmian decyzji');
  });

  it('shows Statystyki zmian decyzji when phase3 is enabled, Analityka stays hidden without phase2', async () => {
    const nav = (await render(config(false, true))).querySelector('nav')?.textContent ?? '';
    expect(nav).toContain('Statystyki zmian decyzji');
    expect(nav).not.toContain('Analityka');
  });

  it('shows Analityka when phase2 is enabled', async () => {
    const nav = (await render(config(true, false))).querySelector('nav')?.textContent ?? '';
    expect(nav).toContain('Analityka');
  });

  it('shows a full-page Polish error instead of the shell when the config failed', async () => {
    const el = await render(null);
    expect(el.textContent).toContain('Nie udało się połączyć z serwerem');
    expect(el.querySelector('header')).toBeNull();
  });
});

describe('routing', () => {
  async function navigate(value: AppConfig, url: string) {
    TestBed.configureTestingModule({
      providers: [provideRouter(routes, withComponentInputBinding()), { provide: ConfigService, useValue: stubConfig(value) }],
    });
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url);
    return harness;
  }

  it('redirects / to /nowa-sprawa', async () => {
    const harness = await navigate(config(false, false), '/');
    expect(harness.routeNativeElement?.textContent).toContain('Nowa sprawa');
  });

  it('renders the case placeholder with the id', async () => {
    const harness = await navigate(config(false, false), '/sprawa/42');
    expect(harness.routeNativeElement?.textContent).toContain('Sprawa #42');
  });

  it('redirects /analityka to /nowa-sprawa when phase2 is off', async () => {
    const harness = await navigate(config(false, false), '/analityka');
    expect(harness.routeNativeElement?.textContent).toContain('Nowa sprawa');
  });

  it('renders /analityka when phase2 is on', async () => {
    const harness = await navigate(config(true, false), '/analityka');
    expect(harness.routeNativeElement?.textContent).toContain('Analityka');
  });

  it('redirects /statystyki to /nowa-sprawa when phase3 is off', async () => {
    const harness = await navigate(config(true, false), '/statystyki');
    expect(harness.routeNativeElement?.textContent).toContain('Nowa sprawa');
  });

  it('renders /statystyki when phase3 is on', async () => {
    const harness = await navigate(config(false, true), '/statystyki');
    expect(harness.routeNativeElement?.textContent).toContain('Statystyki zmian decyzji');
  });
});
