import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { MatTableModule } from '@angular/material/table';
import { ruleOutcome } from '../../../shared/status-badge/badge-tones';
import { StatusBadge } from '../../../shared/status-badge/status-badge';
import { RuleResult } from '../case.model';

@Component({
  selector: 'app-rules-table',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatTableModule, StatusBadge],
  template: `
    @if (rows().length === 0) {
      <p class="empty">Brak wyników reguł.</p>
    } @else {
      <table mat-table [dataSource]="rows()">
        <ng-container matColumnDef="id">
          <th mat-header-cell *matHeaderCellDef>ID</th>
          <td mat-cell *matCellDef="let rule">{{ rule.id }}</td>
        </ng-container>
        <ng-container matColumnDef="name">
          <th mat-header-cell *matHeaderCellDef>Nazwa</th>
          <td mat-cell *matCellDef="let rule">
            {{ rule.namePl }}
            <div class="explanation">{{ rule.explanationPl }}</div>
          </td>
        </ng-container>
        <ng-container matColumnDef="result">
          <th mat-header-cell *matHeaderCellDef>Wynik</th>
          <td mat-cell *matCellDef="let rule">
            <app-status-badge [label]="outcome(rule).label" [tone]="outcome(rule).tone" />
          </td>
        </ng-container>
        <ng-container matColumnDef="inputs">
          <th mat-header-cell *matHeaderCellDef>Dane wejściowe</th>
          <td mat-cell *matCellDef="let rule">
            @for (entry of entries(rule); track entry[0]) {
              <div>{{ entry[0] }}: {{ entry[1] }}</div>
            }
          </td>
        </ng-container>
        <tr mat-header-row *matHeaderRowDef="columns"></tr>
        <tr mat-row *matRowDef="let row; columns: columns"></tr>
      </table>
    }
  `,
  styles: `
    :host {
      display: block;
      overflow-x: auto;
    }
    table {
      width: 100%;
    }
    td,
    th {
      vertical-align: top;
      padding: 8px;
    }
    .explanation {
      font: var(--mat-sys-body-small);
      color: var(--mat-sys-on-surface-variant);
    }
    .empty {
      color: var(--mat-sys-on-surface-variant);
    }
  `,
})
export class RulesTable {
  readonly rules = input.required<RuleResult[] | null>();

  protected readonly columns = ['id', 'name', 'result', 'inputs'];
  protected readonly rows = computed(() => this.rules() ?? []);

  protected outcome(rule: RuleResult) {
    return ruleOutcome(rule.result);
  }

  protected entries(rule: RuleResult): [string, string][] {
    return Object.entries(rule.inputs ?? {});
  }
}
