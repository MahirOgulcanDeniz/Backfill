import { Component, computed, input } from '@angular/core';

export interface Bar {
  label: string;
  value: number;
  /** The value as shown next to the bar. */
  text: string;
}

/** A small horizontal bar chart. It is a real table, so every value can be read without the bars. */
@Component({
  selector: 'app-bar-list',
  template: `
    <table>
      <caption>
        {{
          caption()
        }}
      </caption>
      <tbody>
        @for (bar of bars(); track bar.label) {
          <tr>
            <th scope="row">{{ bar.label }}</th>
            <td>
              <div class="line">
                <span class="bar" [style.width.%]="(bar.value / scale()) * 100"></span>
                <span class="value">{{ bar.text }}</span>
              </div>
            </td>
          </tr>
        }
      </tbody>
    </table>
  `,
  styles: `
    table {
      width: 100%;
      border-collapse: collapse;
    }
    caption {
      margin-bottom: 0.6rem;
      font: 650 1.2rem/1.2 var(--display);
      text-align: left;
    }
    th {
      width: 1%;
      padding: 0.25rem 0.9rem 0.25rem 0;
      font-weight: 450;
      text-align: left;
      white-space: nowrap;
    }
    td {
      padding: 0.25rem 0;
    }
    .line {
      display: flex;
      align-items: center;
      gap: 0.5rem;
      /* Room for the value after the longest bar. */
      padding-right: 3rem;
      border-left: 1px solid #a9b4d0;
    }
    .bar {
      flex: none;
      height: 16px;
      border-radius: 0 4px 4px 0;
      background: var(--blue);
    }
    .value {
      margin-right: -3rem;
      font-size: 0.93rem;
      font-variant-numeric: tabular-nums;
    }
  `,
})
export class BarList {
  readonly caption = input.required<string>();
  readonly bars = input.required<Bar[]>();
  /** The value of a full-width bar; by default the largest one. */
  readonly max = input<number>();

  protected readonly scale = computed(
    () => Math.max(this.max() ?? 0, ...this.bars().map((bar) => bar.value)) || 1,
  );
}
