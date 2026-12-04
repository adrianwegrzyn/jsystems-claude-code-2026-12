/** Mirrors OrderLookupResponse and CaseSubmission (ADR-001 section 4). */
export type CaseType = 'RETURN' | 'COMPLAINT';
export type OrderStatus = 'completed' | 'cancelled' | 'pending';

export interface OrderItem {
  itemId: number;
  productId: number;
  productName: string;
  equipmentCategory: string;
  unitPrice: number;
}

export interface HistoryEntry {
  date: string;
  productName: string;
  type: CaseType;
  decision: string;
  source: 'HISTORICAL' | 'APP_CASE';
}

export interface OrderLookup {
  orderNumber: number;
  orderDate: string;
  status: OrderStatus;
  customerCountry: string;
  items: OrderItem[];
  history: { entries: HistoryEntry[]; remainingCount: number };
}

export interface CaseSubmission {
  type: CaseType;
  orderNumber?: string;
  orderItemId?: number;
  equipmentCategory: string;
  modelName: string;
  purchaseDate: string;
  reasonCategory: string;
  description: string;
  continueWithoutOrder: boolean;
}
