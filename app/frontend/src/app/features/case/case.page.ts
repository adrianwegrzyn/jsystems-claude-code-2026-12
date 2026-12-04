import { Component, input } from '@angular/core';

@Component({
  selector: 'app-case-page',
  template: '<h1>Sprawa #{{ id() }}</h1>',
})
export class CasePage {
  /** Bound from the `:id` route parameter. */
  readonly id = input.required<string>();
}
