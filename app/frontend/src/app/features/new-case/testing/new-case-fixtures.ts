// Test fixtures for the new-case page. The JSON SHAPE (keys, nesting, enum codes, nulls) is copied verbatim
// from the real backend captures of 2026-12-04 (T18 brief, "Captures"); they hold no model output:
//   APP_CONFIG       <- config.http
//   ORDER_5026       <- order-5026.http (one item, completed, 5 history entries + remainingCount 1)
//   ORDER_5042       <- order-5042.http (two items, empty history)
//   ORDER_5022       <- order-5022.http (three items)
//   ORDER_4401       <- order-4401.http (cancelled)
//   ORDER_4996       <- order-4996.http (pending)
//   NOT_FOUND_BODY   <- order-9999999.http (404 problem+json)
//   BAD_NUMBER_BODY  <- order-abc.http (400 problem+json)
//   SUBMIT_400_BODY  <- submit-400.http (400 problem+json with fieldErrors)
import { AppConfig } from '../../../core/app-config';
import { OrderLookup } from '../new-case.model';

export const APP_CONFIG: AppConfig = {
  businessDate: '2026-07-01',
  features: { phase2: false, phase3: false },
  limits: {
    descriptionMinComplaint: 10,
    descriptionMax: 2000,
    chatMessageMax: 2000,
    imageMaxBytes: 10485760,
    allowedFormats: ['JPEG', 'PNG', 'WEBP'],
  },
  equipmentCategories: [
    { code: 'LAPTOP', label: 'laptop' },
    { code: 'MONITOR', label: 'monitor' },
    { code: 'ROUTER', label: 'router' },
    { code: 'SMARTPHONE', label: 'smartfon' },
    { code: 'SMARTWATCH', label: 'smartwatch' },
    { code: 'TABLET', label: 'tablet' },
    { code: 'HEADPHONES', label: 'słuchawki' },
  ],
  reasonCategories: {
    RETURN: [
      { code: 'CHANGED_MIND', label: 'Zmiana decyzji' },
      { code: 'NOT_AS_EXPECTED', label: 'Nie spełnia oczekiwań' },
      { code: 'WRONG_ITEM_DELIVERED', label: 'Dostarczono niewłaściwy produkt' },
    ],
    COMPLAINT: [
      { code: 'BATTERY_ISSUE', label: 'Problem z baterią' },
      { code: 'CONNECTIVITY_ISSUES', label: 'Problemy z łącznością' },
      { code: 'DAMAGED_IN_TRANSPORT', label: 'Uszkodzenie w transporcie' },
      { code: 'MANUFACTURING_DEFECT', label: 'Wada fabryczna' },
      { code: 'PERFORMANCE_ISSUES', label: 'Problemy z wydajnością' },
      { code: 'SCREEN_DEFECT', label: 'Wada ekranu' },
    ],
  },
  stageLabels: {
    IMAGE: 'Analiza zdjęcia',
    RULES: 'Reguły',
    JEV: 'Model decyzyjny',
    AGENT: 'Propozycja agenta',
  },
  decisionLabels: {
    ACCEPTED: 'Uznana',
    REJECTED: 'Odrzucona',
    PARTIAL_REFUND: 'Częściowy zwrot',
  },
  nextStepLabels: {
    READY: 'Propozycja gotowa',
    NEEDS_REVIEW: 'Wymaga weryfikacji',
    ASK_CUSTOMER: 'Dopytaj klienta',
  },
};

const appCase = (date: string) => ({
  date,
  productName: 'Pixelon One 15',
  type: 'COMPLAINT' as const,
  decision: 'ACCEPTED',
  source: 'APP_CASE' as const,
});

export const ORDER_5026: OrderLookup = {
  orderNumber: 5026,
  orderDate: '2026-06-25',
  status: 'completed',
  customerCountry: 'SK',
  items: [
    {
      itemId: 6860,
      productId: 24,
      productName: 'Pixelon One 15',
      equipmentCategory: 'SMARTPHONE',
      unitPrice: 2219.61,
    },
  ],
  history: {
    entries: [
      appCase('2026-12-04'),
      appCase('2026-12-04'),
      appCase('2026-12-04'),
      appCase('2026-12-04'),
      appCase('2026-12-04'),
    ],
    remainingCount: 1,
  },
};

export const ORDER_5042: OrderLookup = {
  orderNumber: 5042,
  orderDate: '2026-06-06',
  status: 'completed',
  customerCountry: 'ES',
  items: [
    { itemId: 6879, productId: 40, productName: 'Nexon One 29', equipmentCategory: 'LAPTOP', unitPrice: 2653.6 },
    {
      itemId: 6880,
      productId: 24,
      productName: 'Pixelon One 15',
      equipmentCategory: 'SMARTPHONE',
      unitPrice: 2500.39,
    },
  ],
  history: { entries: [], remainingCount: 0 },
};

export const ORDER_5022: OrderLookup = {
  orderNumber: 5022,
  orderDate: '2026-06-23',
  status: 'completed',
  customerCountry: 'FR',
  items: [
    {
      itemId: 6854,
      productId: 24,
      productName: 'Pixelon One 15',
      equipmentCategory: 'SMARTPHONE',
      unitPrice: 2218.44,
    },
    {
      itemId: 6855,
      productId: 27,
      productName: 'Iberia Mini 23',
      equipmentCategory: 'HEADPHONES',
      unitPrice: 958.24,
    },
    {
      itemId: 6856,
      productId: 60,
      productName: 'SonicWave Edge 4',
      equipmentCategory: 'HEADPHONES',
      unitPrice: 211.25,
    },
  ],
  history: {
    entries: [
      {
        date: '2026-04-29',
        productName: 'Nexon Go 22',
        type: 'COMPLAINT',
        decision: 'REJECTED',
        source: 'HISTORICAL',
      },
    ],
    remainingCount: 0,
  },
};

export const ORDER_4401: OrderLookup = {
  orderNumber: 4401,
  orderDate: '2026-03-28',
  status: 'cancelled',
  customerCountry: 'FR',
  items: [
    {
      itemId: 5994,
      productId: 42,
      productName: 'Nexon Go 22',
      equipmentCategory: 'SMARTPHONE',
      unitPrice: 3099.72,
    },
  ],
  history: {
    entries: [
      {
        date: '2026-03-18',
        productName: 'Pixelon Edge 27',
        type: 'COMPLAINT',
        decision: 'ACCEPTED',
        source: 'HISTORICAL',
      },
      {
        date: '2026-03-13',
        productName: 'Quantix SE 9',
        type: 'RETURN',
        decision: 'PARTIAL_REFUND',
        source: 'HISTORICAL',
      },
    ],
    remainingCount: 0,
  },
};

export const ORDER_4996: OrderLookup = {
  orderNumber: 4996,
  orderDate: '2026-06-26',
  status: 'pending',
  customerCountry: 'FR',
  items: [
    { itemId: 6818, productId: 1, productName: 'Nexon X15', equipmentCategory: 'LAPTOP', unitPrice: 6663.09 },
  ],
  history: {
    entries: [
      {
        date: '2026-06-30',
        productName: 'Aurix ProBook 14',
        type: 'COMPLAINT',
        decision: 'ACCEPTED',
        source: 'HISTORICAL',
      },
      {
        date: '2025-08-28',
        productName: 'Nexon X15',
        type: 'COMPLAINT',
        decision: 'REJECTED',
        source: 'HISTORICAL',
      },
    ],
    remainingCount: 0,
  },
};

export const NOT_FOUND_BODY = JSON.stringify({
  detail: 'Nie znaleziono zamówienia o numerze 9999999',
  status: 404,
  title: 'Not Found',
  code: 'NOT_FOUND',
});

export const BAD_NUMBER_BODY = JSON.stringify({
  detail: 'Numer zamówienia musi być liczbą',
  status: 400,
  title: 'Bad Request',
  code: 'VALIDATION_FAILED',
});

export const SUBMIT_400_BODY = JSON.stringify({
  detail: 'Nieprawidłowe dane żądania',
  status: 400,
  title: 'Bad Request',
  code: 'VALIDATION_FAILED',
  fieldErrors: {
    description: 'Opis jest wymagany dla reklamacji (min. 10 znaków)',
    image: 'Dodaj zdjęcie urządzenia',
    equipmentCategory: 'Wybierz kategorię sprzętu',
    modelName: 'Podaj model urządzenia',
    purchaseDate: 'Data zakupu nie może być późniejsza niż 2026-07-01',
    reasonCategory: 'Kategoria przyczyny nie pasuje do typu zgłoszenia',
  },
});

export const PROBLEM_HEADERS = { 'Content-Type': 'application/problem+json' };
