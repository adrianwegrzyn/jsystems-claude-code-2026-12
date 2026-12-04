import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { DateAdapter, MAT_DATE_FORMATS, MAT_DATE_LOCALE } from '@angular/material/core';
import { MatDatepickerIntl, MatDatepickerModule } from '@angular/material/datepicker';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { map } from 'rxjs';
import { ConfigService } from '../../core/config.service';
import { StageProgress } from '../../shared/stage-progress/stage-progress';
import { differenceWarnings, UNVERIFIED_WARNING } from './difference-warnings';
import { ISO_DATE_FORMATS, IsoDateAdapter, fromIsoDate, toIsoDate } from './iso-date-adapter';
import { CaseSubmission, CaseType, OrderLookup } from './new-case.model';
import { NewCaseStore } from './new-case.store';
import {
  MESSAGES,
  POSITIVE_INTEGER,
  descriptionValidator,
  orderNumberValidator,
  purchaseDateValidator,
  required,
} from './new-case.validators';
import { PolishDatepickerIntl } from './polish-datepicker-intl';
import { OrderSummary } from './order-summary/order-summary';

type FieldName =
  | 'type'
  | 'orderNumber'
  | 'orderItemId'
  | 'equipmentCategory'
  | 'modelName'
  | 'purchaseDate'
  | 'reasonCategory'
  | 'description';

const EXTENSIONS: Record<string, string[]> = { JPEG: ['jpg', 'jpeg'], PNG: ['png'], WEBP: ['webp'] };

/** `/nowa-sprawa`: the form of PRD 9.1 with order lookup, autofill, warnings and the streamed submission. */
@Component({
  selector: 'app-new-case-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [
    NewCaseStore,
    { provide: DateAdapter, useClass: IsoDateAdapter },
    { provide: MAT_DATE_FORMATS, useValue: ISO_DATE_FORMATS },
    { provide: MAT_DATE_LOCALE, useValue: 'pl-PL' },
    { provide: MatDatepickerIntl, useClass: PolishDatepickerIntl },
  ],
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatDatepickerModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressSpinnerModule,
    MatSelectModule,
    OrderSummary,
    StageProgress,
  ],
  templateUrl: './new-case.page.html',
  styleUrl: './new-case.page.scss',
})
export class NewCasePage {
  protected readonly store = inject(NewCaseStore);
  private readonly configService = inject(ConfigService);
  private readonly config = this.configService.config;

  private readonly limits = this.config()!.limits;
  private readonly businessDate = this.config()!.businessDate;

  readonly form = new FormGroup({
    type: new FormControl<CaseType | null>(null, [required(MESSAGES.type)]),
    orderNumber: new FormControl('', { nonNullable: true, validators: [orderNumberValidator] }),
    orderItemId: new FormControl<number | null>(null),
    equipmentCategory: new FormControl<string | null>(null, [required(MESSAGES.equipmentCategory)]),
    modelName: new FormControl('', { nonNullable: true, validators: [required(MESSAGES.modelName)] }),
    purchaseDate: new FormControl<Date | null>(null, [purchaseDateValidator(this.businessDate)]),
    reasonCategory: new FormControl<string | null>(null, [required(MESSAGES.reasonCategory)]),
    description: new FormControl('', {
      nonNullable: true,
      validators: [descriptionValidator(this.limits.descriptionMinComplaint, this.limits.descriptionMax)],
    }),
  });

  private readonly value = toSignal(this.form.valueChanges.pipe(map(() => this.form.getRawValue())), {
    initialValue: this.form.getRawValue(),
  });

  protected readonly equipmentCategories = computed(() => this.config()?.equipmentCategories ?? []);
  protected readonly reasonOptions = computed(() => {
    const type = this.value().type;
    return (type && this.config()?.reasonCategories[type]) || [];
  });
  protected readonly isComplaint = computed(() => this.value().type === 'COMPLAINT');
  protected readonly selectedItemId = computed(() => this.value().orderItemId);

  protected readonly warnings = computed(() => {
    const order = this.store.order();
    if (!order) {
      return [UNVERIFIED_WARNING];
    }
    const item = order.items.find((i) => i.itemId === this.value().orderItemId) ?? null;
    if (!item) {
      return [];
    }
    const { equipmentCategory, modelName, purchaseDate } = this.value();
    const labels = Object.fromEntries(this.equipmentCategories().map((c) => [c.code, c.label]));
    return differenceWarnings(
      { equipmentCategory, modelName, purchaseDate: purchaseDate ? toIsoDate(purchaseDate) : null },
      item,
      order.orderDate,
      labels,
    );
  });

  /** The attached image; null when none or when the chosen file was rejected. */
  readonly imageFile = signal<File | null>(null);
  protected readonly previewUrl = signal<string | null>(null);
  private readonly imageError = signal<string | null>(null);
  private readonly attempted = signal(false);
  protected readonly imageMessage = computed(
    () => this.imageError() ?? (this.attempted() && !this.imageFile() ? MESSAGES.imageMissing : null),
  );

  private lastOrderValue = '';

  constructor() {
    this.form.controls.type.valueChanges.subscribe(() => {
      this.form.controls.reasonCategory.setValue(null);
      this.form.controls.description.updateValueAndValidity();
    });
    this.form.controls.orderNumber.valueChanges.subscribe(() => this.store.clearLookupError());

    // Disable while the submission runs; re-enable and show the server's field errors after a 400.
    effect(() => {
      const submitting = this.store.submitting();
      const fieldErrors = this.store.fieldErrors();
      untracked(() => {
        if (submitting) {
          this.form.disable({ emitEvent: false });
        } else {
          this.form.enable({ emitEvent: false });
          this.applyFieldErrors(fieldErrors);
        }
      });
    });

    inject(DestroyRef).onDestroy(() => this.releasePreview());
  }

  protected message(name: FieldName): string | null {
    return (this.form.controls[name].errors?.['msg'] as string | undefined) ?? null;
  }

  protected showError(name: FieldName): boolean {
    const control = this.form.controls[name];
    return control.invalid && (control.touched || this.attempted());
  }

  protected async onOrderBlur(): Promise<void> {
    const control = this.form.controls.orderNumber;
    const text = control.value.trim();
    if (text === this.lastOrderValue) {
      return;
    }
    this.lastOrderValue = text;
    if (!POSITIVE_INTEGER.test(text)) {
      this.resetOrder();
      return;
    }
    if (!(await this.store.lookup(Number(text)))) {
      return;
    }
    const order = this.store.order();
    if (!order) {
      this.resetItem();
      return;
    }
    this.resetItem(order);
    if (order.items.length === 1) {
      this.form.controls.orderItemId.setValue(order.items[0].itemId);
      this.fillFromItem(order, order.items[0].itemId);
    }
  }

  protected onItemSelected(itemId: number): void {
    const order = this.store.order();
    if (order) {
      this.fillFromItem(order, itemId);
    }
  }

  protected onFileChosen(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) {
      return;
    }
    this.releasePreview();
    const error = this.checkImage(file);
    this.imageError.set(error);
    if (error) {
      this.imageFile.set(null);
    } else {
      this.imageFile.set(file);
      this.previewUrl.set(URL.createObjectURL(file));
    }
    input.value = '';
  }

  protected removeImage(): void {
    this.releasePreview();
    this.imageFile.set(null);
    this.imageError.set(null);
  }

  protected submit(): void {
    this.attempted.set(true);
    this.form.markAllAsTouched();
    const image = this.imageFile();
    if (this.store.submitting() || this.form.invalid || !image) {
      return;
    }
    this.store.submit(this.buildSubmission(), image);
  }

  private buildSubmission(): CaseSubmission {
    const v = this.form.getRawValue();
    const orderNumber = v.orderNumber.trim();
    return {
      type: v.type!,
      orderNumber: POSITIVE_INTEGER.test(orderNumber) ? orderNumber : undefined,
      orderItemId: v.orderItemId ?? undefined,
      equipmentCategory: v.equipmentCategory!,
      modelName: v.modelName.trim(),
      purchaseDate: toIsoDate(v.purchaseDate!),
      reasonCategory: v.reasonCategory!,
      description: v.description,
      continueWithoutOrder: !this.store.order(),
    };
  }

  private resetOrder(): void {
    this.store.clearOrder();
    this.resetItem();
  }

  /** Clears the item choice; an order with 2-3 items makes the choice required (AC-04). */
  private resetItem(order?: OrderLookup): void {
    const control = this.form.controls.orderItemId;
    control.setValue(null);
    control.setValidators(order && order.items.length > 1 ? [required(MESSAGES.orderItem)] : []);
    control.updateValueAndValidity();
  }

  private fillFromItem(order: OrderLookup, itemId: number): void {
    const item = order.items.find((i) => i.itemId === itemId);
    if (!item) {
      return;
    }
    this.form.patchValue({
      equipmentCategory: item.equipmentCategory,
      modelName: item.productName,
      purchaseDate: fromIsoDate(order.orderDate),
    });
  }

  private applyFieldErrors(errors: Record<string, string>): void {
    for (const [field, msg] of Object.entries(errors)) {
      if (field === 'image') {
        this.imageError.set(msg);
        continue;
      }
      const control = this.form.get(field);
      if (control) {
        control.setErrors({ msg });
        control.markAsTouched();
      }
    }
  }

  private checkImage(file: File): string | null {
    const allowed = this.limits.allowedFormats.map((f) => f.toUpperCase());
    const extension = file.name.split('.').pop()?.toLowerCase() ?? '';
    const extensionOk = allowed.some((f) => EXTENSIONS[f]?.includes(extension));
    const mime = file.type.toLowerCase();
    const mimeOk = !mime || allowed.some((f) => mime === `image/${f.toLowerCase()}`);
    if (!extensionOk || !mimeOk) {
      return MESSAGES.imageFormat;
    }
    return file.size > this.limits.imageMaxBytes ? MESSAGES.imageSize(this.limits.imageMaxBytes) : null;
  }

  private releasePreview(): void {
    const url = this.previewUrl();
    if (url) {
      URL.revokeObjectURL(url);
      this.previewUrl.set(null);
    }
  }
}
