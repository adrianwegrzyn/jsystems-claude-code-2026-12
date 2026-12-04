import { vi } from 'vitest';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { ConfigService } from '../../../core/config.service';
import { NewCasePage } from '../new-case.page';
import { NewCaseStore } from '../new-case.store';
import { APP_CONFIG } from './new-case-fixtures';

/** Drives the real page the way a tester would: DOM events, Material overlays, HttpTestingController. */
export class Harness {
  readonly http = TestBed.inject(HttpTestingController);
  readonly router = TestBed.inject(Router);
  readonly navigate = vi.spyOn(this.router, 'navigate').mockResolvedValue(true);
  readonly fixture: ComponentFixture<NewCasePage> = TestBed.createComponent(NewCasePage);
  readonly store = this.fixture.debugElement.injector.get(NewCaseStore);

  static create(): Harness {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    TestBed.inject(ConfigService).config.set(APP_CONFIG);
    const harness = new Harness();
    harness.fixture.detectChanges();
    return harness;
  }

  get el(): HTMLElement {
    return this.fixture.nativeElement as HTMLElement;
  }

  get page(): NewCasePage {
    return this.fixture.componentInstance;
  }

  async settle(): Promise<void> {
    this.fixture.detectChanges();
    await this.fixture.whenStable();
    this.fixture.detectChanges();
  }

  field(name: string): HTMLElement {
    const field = this.el.querySelector<HTMLElement>(`[data-field="${name}"]`);
    if (!field) {
      throw new Error(`No field ${name}`);
    }
    return field;
  }

  fieldNames(): string[] {
    return Array.from(this.el.querySelectorAll('[data-field]')).map((f) => f.getAttribute('data-field')!);
  }

  label(name: string): string {
    return this.field(name).querySelector('mat-label, .field-label')!.textContent!.replace(/\s+/g, ' ').trim();
  }

  /** Visible error text under a field (mat-error or the plain error line). */
  error(name: string): string | null {
    const node = this.field(name).querySelector('mat-error, .field-error');
    return node ? node.textContent!.trim() : null;
  }

  control(name: string): HTMLInputElement | HTMLTextAreaElement {
    return this.field(name).querySelector<HTMLInputElement | HTMLTextAreaElement>('input, textarea')!;
  }

  async type(name: string, value: string): Promise<void> {
    const control = this.control(name);
    control.value = value;
    control.dispatchEvent(new Event('input', { bubbles: true }));
    await this.settle();
  }

  async blur(name: string): Promise<void> {
    this.control(name).dispatchEvent(new Event('blur'));
    await this.settle();
  }

  async typeAndBlur(name: string, value: string): Promise<void> {
    await this.type(name, value);
    await this.blur(name);
  }

  async chooseType(label: 'Reklamacja' | 'Zwrot'): Promise<void> {
    const button = Array.from(this.field('type').querySelectorAll('button')).find(
      (b) => b.textContent!.trim() === label,
    );
    button!.click();
    await this.settle();
  }

  /** Opens a mat-select (if closed) and returns its option labels. */
  async openSelect(name: string): Promise<string[]> {
    const select = this.field(name).querySelector<HTMLElement>('mat-select')!;
    if (select.getAttribute('aria-expanded') !== 'true') {
      select.querySelector<HTMLElement>('.mat-mdc-select-trigger')!.click();
      await this.settle();
    }
    return this.optionElements(name).map((o) => o.textContent!.trim());
  }

  private optionElements(name: string): HTMLElement[] {
    const select = this.field(name).querySelector<HTMLElement>('mat-select')!;
    const panel = document.getElementById(select.getAttribute('aria-controls')!);
    return Array.from(panel?.querySelectorAll<HTMLElement>('mat-option') ?? []);
  }

  async pick(name: string, optionLabel: string): Promise<void> {
    await this.openSelect(name);
    const option = this.optionElements(name).find((o) => o.textContent!.trim() === optionLabel);
    if (!option) {
      throw new Error(`No option ${optionLabel}`);
    }
    option.click();
    await this.settle();
  }

  async attach(file: File): Promise<void> {
    const input = this.el.querySelector<HTMLInputElement>('input[type="file"]')!;
    Object.defineProperty(input, 'files', { value: [file], configurable: true });
    input.dispatchEvent(new Event('change', { bubbles: true }));
    await this.settle();
  }

  button(text: string): HTMLButtonElement | undefined {
    return Array.from(this.el.querySelectorAll('button')).find((b) => b.textContent!.trim() === text);
  }

  async submit(): Promise<void> {
    this.el.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }));
    await this.settle();
  }

  /** Types the order number, blurs, and answers the lookup with `order`. */
  async lookup(orderNumber: number, order: object): Promise<void> {
    await this.type('orderNumber', String(orderNumber));
    await this.blur('orderNumber');
    this.http.expectOne(`/api/orders/${orderNumber}`).flush(order);
    await this.settle();
  }

  /** Fills every field with valid values (complaint, no order). */
  async fillValid(file = jpeg()): Promise<void> {
    await this.chooseType('Reklamacja');
    await this.pick('equipmentCategory', 'smartfon');
    await this.typeAndBlur('modelName', 'Pixelon One 15');
    await this.typeAndBlur('purchaseDate', '2026-06-25');
    await this.pick('reasonCategory', 'Problem z baterią');
    await this.typeAndBlur('description', 'Telefon nie ładuje się od kilku dni.');
    await this.attach(file);
  }

  postRequest(): TestRequest {
    return this.http.expectOne({ method: 'POST', url: '/api/cases' });
  }
}

/** A tiny in-memory file; its bytes are not an image (only the client-side type/size checks read it). */
export function jpeg(name = 'telefon.jpg', type = 'image/jpeg'): File {
  return new File(['x'], name, { type });
}

export function stubObjectUrls(): void {
  let counter = 0;
  Object.defineProperty(URL, 'createObjectURL', {
    value: vi.fn(() => `blob:test-${++counter}`),
    configurable: true,
    writable: true,
  });
  Object.defineProperty(URL, 'revokeObjectURL', { value: vi.fn(), configurable: true, writable: true });
}
