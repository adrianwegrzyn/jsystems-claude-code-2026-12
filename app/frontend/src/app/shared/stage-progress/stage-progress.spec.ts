import { TestBed } from '@angular/core/testing';
import { StageProgress } from './stage-progress';
import { STAGE_ORDER, StageStep, applyStageEvent, initialSteps } from './stage-steps';

const LABELS = {
  IMAGE: 'Analiza zdjęcia',
  RULES: 'Reguły',
  JEV: 'Model decyzyjny',
  AGENT: 'Propozycja agenta',
};

describe('stage steps', () => {
  it('starts every stage as pending, in pipeline order, with Polish labels', () => {
    const steps = initialSteps(LABELS);
    expect(steps.map((s) => s.code)).toEqual([...STAGE_ORDER]);
    expect(steps.map((s) => s.label)).toEqual(Object.values(LABELS));
    expect(steps.every((s) => s.state === 'pending')).toBe(true);
  });

  it('can start with the stages before a given one already done (retry)', () => {
    const steps = initialSteps(LABELS, 'JEV');
    expect(steps.map((s) => s.state)).toEqual(['done', 'done', 'pending', 'pending']);
  });

  it('maps STARTED, COMPLETED and FAILED events onto the matching stage', () => {
    let steps = initialSteps(LABELS);
    steps = applyStageEvent(steps, { stage: 'IMAGE', status: 'STARTED' });
    expect(steps[0].state).toBe('running');
    steps = applyStageEvent(steps, { stage: 'IMAGE', status: 'COMPLETED' });
    expect(steps[0].state).toBe('done');
    steps = applyStageEvent(steps, { stage: 'RULES', status: 'FAILED' });
    expect(steps[1].state).toBe('failed');
  });

  it('ignores an unknown stage code', () => {
    const steps = initialSteps(LABELS);
    expect(applyStageEvent(steps, { stage: 'NOPE', status: 'STARTED' })).toEqual(steps);
  });
});

describe('StageProgress', () => {
  it('renders one row per step with a state marker and the label', () => {
    const fixture = TestBed.createComponent(StageProgress);
    const steps: StageStep[] = [
      { code: 'IMAGE', label: 'Analiza zdjęcia', state: 'done' },
      { code: 'RULES', label: 'Reguły', state: 'running' },
      { code: 'JEV', label: 'Model decyzyjny', state: 'failed' },
      { code: 'AGENT', label: 'Propozycja agenta', state: 'pending' },
    ];
    fixture.componentRef.setInput('steps', steps);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const rows = Array.from(el.querySelectorAll('li'));
    expect(rows.map((r) => r.textContent)).toEqual([
      expect.stringContaining('Analiza zdjęcia'),
      expect.stringContaining('Reguły'),
      expect.stringContaining('Model decyzyjny'),
      expect.stringContaining('Propozycja agenta'),
    ]);
    expect(rows.map((r) => r.getAttribute('data-state'))).toEqual(['done', 'running', 'failed', 'pending']);
    expect(el.querySelector('mat-progress-spinner')).not.toBeNull();
    expect(rows[0].textContent).toContain('check_circle');
    expect(rows[2].textContent).toContain('error');
  });
});
