import { ChangeDetectionStrategy, Component, computed, input, model, output } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { overLimitText } from './chat.model';

/** Textarea with an "n/max" counter, *Wyślij* and, while a reply streams, *Stop*. Reusable by the analytics chat. */
@Component({
  selector: 'app-chat-composer',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule, MatFormFieldModule, MatInputModule],
  template: `
    <mat-form-field appearance="outline" subscriptSizing="dynamic">
      <mat-label>Wiadomość</mat-label>
      <textarea
        matInput
        rows="2"
        [value]="draft()"
        [disabled]="streaming()"
        (input)="onInput($event)"
        (keydown.enter)="onEnter($event)"
      ></textarea>
      <mat-hint align="end">{{ length() }}/{{ max() }}</mat-hint>
    </mat-form-field>
    @if (message(); as text) {
      <p class="error" role="alert">{{ text }}</p>
    }
    <div class="actions">
      @if (streaming()) {
        <button matButton="outlined" type="button" (click)="stop.emit()">Stop</button>
      }
      <button
        matButton="filled"
        class="hsdc-btn-compact"
        type="button"
        [disabled]="!canSend()"
        (click)="submit()"
      >
        Wyślij
      </button>
    </div>
  `,
  styles: `
    :host {
      display: grid;
      gap: 8px;
    }
    mat-form-field {
      width: 100%;
    }
    .actions {
      display: flex;
      justify-content: flex-end;
      gap: 12px;
    }
    .error {
      margin: 0;
      padding: 8px 12px;
      border-radius: var(--hsdc-radius-sm);
      background: var(--hsdc-error-bg);
      color: var(--hsdc-error);
      font: var(--mat-sys-body-small);
    }
  `,
})
export class ChatComposer {
  readonly max = input(2000);
  readonly streaming = input(false);
  /** A backend problem+json `detail` to show under the field. */
  readonly error = input<string | null>(null);
  readonly draft = model('');

  readonly send = output<string>();
  readonly stop = output<void>();

  protected readonly length = computed(() => this.draft().length);
  protected readonly overLimit = computed(() => this.length() > this.max());
  protected readonly canSend = computed(
    () => !this.streaming() && !this.overLimit() && this.draft().trim().length > 0,
  );
  protected readonly message = computed(() =>
    this.overLimit() ? overLimitText(this.max()) : this.error(),
  );

  protected onInput(event: Event): void {
    this.draft.set((event.target as HTMLTextAreaElement).value);
  }

  protected onEnter(event: Event): void {
    if ((event as KeyboardEvent).shiftKey) {
      return;
    }
    event.preventDefault();
    this.submit();
  }

  protected submit(): void {
    if (this.canSend()) {
      this.send.emit(this.draft().trim());
    }
  }
}
