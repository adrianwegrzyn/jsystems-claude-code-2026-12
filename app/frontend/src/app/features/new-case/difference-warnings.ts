import { OrderItem } from './new-case.model';

export const UNVERIFIED_WARNING = 'Zamówienie niezweryfikowane — sprawa trafi do weryfikacji';

export interface FormFacts {
  equipmentCategory: string | null;
  modelName: string | null;
  /** `RRRR-MM-DD` or null. */
  purchaseDate: string | null;
}

const same = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();

const line = (field: string, formValue: string, orderValue: string) =>
  `${field}: formularz „${formValue}”, zamówienie „${orderValue}”`;

/**
 * AC-06: one line per field that differs from the selected order item, naming both values.
 * Empty form values are not differences (they are validation errors). Without an item the order is unverified.
 */
export function differenceWarnings(
  form: FormFacts,
  item: OrderItem | null,
  orderDate: string | null,
  categoryLabels: Record<string, string>,
): string[] {
  if (!item) {
    return [UNVERIFIED_WARNING];
  }
  const lines: string[] = [];
  if (form.equipmentCategory && form.equipmentCategory !== item.equipmentCategory) {
    lines.push(
      line(
        'Kategoria sprzętu',
        categoryLabels[form.equipmentCategory] ?? form.equipmentCategory,
        categoryLabels[item.equipmentCategory] ?? item.equipmentCategory,
      ),
    );
  }
  if (form.modelName?.trim() && !same(form.modelName, item.productName)) {
    lines.push(line('Model urządzenia', form.modelName.trim(), item.productName));
  }
  if (form.purchaseDate && orderDate && form.purchaseDate !== orderDate) {
    lines.push(line('Data zakupu', form.purchaseDate, orderDate));
  }
  return lines;
}
