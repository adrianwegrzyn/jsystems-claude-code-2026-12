import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { ImageView } from '../case.model';

/** Section 2: the thumbnail served by `GET /api/cases/{id}/image` and the image description. */
@Component({
  selector: 'app-case-image',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (imageUrl(); as url) {
      <img [src]="url" alt="Zdjęcie urządzenia" />
    }
    @if (description(); as image) {
      <p>{{ image.text }}</p>
    } @else {
      <p class="empty">Brak opisu zdjęcia.</p>
    }
  `,
  styles: `
    :host {
      display: flex;
      gap: 16px;
      align-items: flex-start;
    }
    img {
      width: 120px;
      height: 120px;
      object-fit: cover;
      border-radius: var(--hsdc-radius-sm);
      border: 1px solid var(--hsdc-border);
    }
    p {
      margin: 0;
    }
    .empty {
      color: var(--mat-sys-on-surface-variant);
    }
  `,
})
export class CaseImage {
  readonly imageUrl = input.required<string | null>();
  readonly description = input.required<ImageView | null>();
}
