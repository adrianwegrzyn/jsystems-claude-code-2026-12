import { TestBed } from '@angular/core/testing';
import { StageStep } from '../../../shared/stage-progress/stage-steps';
import { StageFailure } from './stage-failure';

describe('StageFailure', () => {
  const steps: StageStep[] = [
    { code: 'IMAGE', label: 'Analiza zdjęcia', state: 'done' },
    { code: 'RULES', label: 'Reguły', state: 'done' },
    { code: 'JEV', label: 'Model decyzyjny', state: 'pending' },
    { code: 'AGENT', label: 'Propozycja agenta', state: 'pending' },
  ];

  function render(extra: { retrying?: boolean; error?: string | null } = {}) {
    const fixture = TestBed.createComponent(StageFailure);
    fixture.componentRef.setInput('stageLabel', 'Model decyzyjny');
    fixture.componentRef.setInput('steps', steps);
    fixture.componentRef.setInput('retrying', extra.retrying ?? false);
    fixture.componentRef.setInput('error', extra.error ?? null);
    let retries = 0;
    fixture.componentInstance.retry.subscribe(() => retries++);
    fixture.detectChanges();
    return { el: fixture.nativeElement as HTMLElement, retries: () => retries };
  }

  it('shows "Etap {nazwa} nie powiódł się" and the Spróbuj ponownie button', () => {
    const { el, retries } = render();
    expect(el.textContent).toContain('Etap Model decyzyjny nie powiódł się');
    const button = el.querySelector('button') as HTMLButtonElement;
    expect(button.textContent!.trim()).toBe('Spróbuj ponownie');
    button.click();
    expect(retries()).toBe(1);
  });

  it('shows the stage progress list inline while retrying and disables the button', () => {
    const { el } = render({ retrying: true });
    expect(el.querySelector('app-stage-progress')).not.toBeNull();
    expect((el.querySelector('button') as HTMLButtonElement).disabled).toBe(true);
  });

  it('does not show the progress list before a retry', () => {
    const { el } = render();
    expect(el.querySelector('app-stage-progress')).toBeNull();
  });

  it('shows a retry error text', () => {
    const { el } = render({ error: 'Sprawa nie wymaga ponowienia' });
    expect(el.querySelector('[role="alert"]')!.textContent).toContain('Sprawa nie wymaga ponowienia');
  });
});
