import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';
import { toIsoDate } from './iso-date-adapter';

/** Exact Polish messages of PRD AC-04..AC-12 and ADR-001 section 5. Every validator reports `{ msg }`. */
export const MESSAGES = {
  type: 'Wybierz typ zgłoszenia',
  orderNumber: 'Numer zamówienia musi być liczbą',
  orderItem: 'Wybierz pozycję zamówienia',
  equipmentCategory: 'Wybierz kategorię sprzętu',
  modelName: 'Podaj model urządzenia',
  purchaseDateMissing: 'Podaj datę zakupu',
  reasonCategory: 'Wybierz kategorię przyczyny',
    imageMissing: 'Dodaj zdjęcie urządzenia',
  imageFormat: 'Dozwolone formaty: JPEG, PNG, WebP',
  descriptionComplaint: (min: number) => `Opis jest wymagany dla reklamacji (min. ${min} znaków)`,
  descriptionMax: (max: number) => `Opis może mieć maksymalnie ${max} znaków`,
  purchaseDateAfter: (businessDate: string) => `Data zakupu nie może być późniejsza niż ${businessDate}`,
  imageSize: (maxBytes: number) => `Plik przekracza limit ${Math.round(maxBytes / (1024 * 1024))} MB`,
} as const;

const fail = (msg: string): ValidationErrors => ({ msg });

export function required(msg: string): ValidatorFn {
  return (control) => {
    const value = control.value;
    const empty = value === null || value === undefined || (typeof value === 'string' && !value.trim());
    return empty ? fail(msg) : null;
  };
}

export const POSITIVE_INTEGER = /^[1-9]\d*$/;

/** Optional field: empty is fine, anything else must be a positive integer. */
export const orderNumberValidator: ValidatorFn = (control) => {
  const value = String(control.value ?? '').trim();
  return value && !POSITIVE_INTEGER.test(value) ? fail(MESSAGES.orderNumber) : null;
};

export function purchaseDateValidator(businessDate: string): ValidatorFn {
  return (control) => {
    const value = control.value as Date | null;
    if (!(value instanceof Date) || Number.isNaN(value.getTime())) {
      return fail(MESSAGES.purchaseDateMissing);
    }
    return toIsoDate(value) > businessDate ? fail(MESSAGES.purchaseDateAfter(businessDate)) : null;
  };
}

/** The 10-character minimum applies to complaints only; it reads the sibling `type` control. */
export function descriptionValidator(minComplaint: number, max: number): ValidatorFn {
  return (control: AbstractControl) => {
    const value = String(control.value ?? '');
    if (value.length > max) {
      return fail(MESSAGES.descriptionMax(max));
    }
    const type = control.parent?.get('type')?.value;
    return type === 'COMPLAINT' && value.trim().length < minComplaint ? fail(MESSAGES.descriptionComplaint(minComplaint)) : null;
  };
}
