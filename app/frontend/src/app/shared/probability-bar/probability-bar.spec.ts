import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ProbabilityBar } from './probability-bar';

describe('ProbabilityBar', () => {
  let fixture: ComponentFixture<ProbabilityBar>;

  function render(probability: number, threshold: number, lowConfidence?: boolean) {
    fixture = TestBed.createComponent(ProbabilityBar);
    fixture.componentRef.setInput('probability', probability);
    fixture.componentRef.setInput('threshold', threshold);
    if (lowConfidence !== undefined) {
      fixture.componentRef.setInput('lowConfidence', lowConfidence);
    }
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows 73% with an integer aria-valuenow and the low-confidence chip for 0.734 under 0.8', () => {
    const el = render(0.734, 0.8);
    const meter = el.querySelector('[role="meter"]')!;
    expect(meter.getAttribute('aria-valuenow')).toBe('73');
    expect(meter.getAttribute('aria-valuemin')).toBe('0');
    expect(meter.getAttribute('aria-valuemax')).toBe('100');
    expect(el.textContent).toContain('73%');
    expect(el.textContent).toContain('niska pewność');
  });

  it('shows 80% and no chip when the probability equals the threshold', () => {
    const el = render(0.8, 0.8);
    expect(el.querySelector('[role="meter"]')!.getAttribute('aria-valuenow')).toBe('80');
    expect(el.textContent).toContain('80%');
    expect(el.textContent).not.toContain('niska pewność');
  });

  it('prefers the backend lowConfidence flag when it is given', () => {
    const el = render(0.9, 0.8, true);
    expect(el.textContent).toContain('niska pewność');
  });

  it('exposes the threshold in the accessible label and as text', () => {
    const el = render(0.734, 0.8);
    expect(el.textContent).toContain('próg 80%');
    expect(el.querySelector('[role="meter"]')!.getAttribute('aria-label')).toBeTruthy();
  });

  it('sets the bar width from the percentage', () => {
    const el = render(0.5, 0.8);
    const fill = el.querySelector('.fill') as HTMLElement;
    expect(fill.style.width).toBe('50%');
  });
});
