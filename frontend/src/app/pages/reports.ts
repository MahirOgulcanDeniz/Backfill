import { httpResource } from '@angular/common/http';
import { Component, computed, signal } from '@angular/core';
import { addDays, clinicToday } from '../core/clinic-time';
import { loadError } from '../core/errors';
import { Report, dayNames } from '../core/models';
import { Bar, BarList } from '../shared/bar-list';
import { DateField } from '../shared/date-field';

@Component({
  selector: 'app-reports',
  imports: [BarList, DateField],
  templateUrl: './reports.html',
  styleUrl: './reports.scss',
})
export class ReportsPage {
  protected readonly from = signal(addDays(clinicToday(), -30));
  /** Includes the coming week, so an appointment recovered just now is already counted. */
  protected readonly to = signal(addDays(clinicToday(), 7));

  protected readonly report = httpResource<Report>(() =>
    this.from() <= this.to()
      ? { url: '/api/admin/reports', params: { from: this.from(), to: this.to() } }
      : undefined,
  );
  protected readonly loadError = computed(() => {
    if (this.from() > this.to()) {
      return 'Başlangıç günü bitiş gününden sonra olamaz.';
    }
    return loadError(this.report);
  });

  protected readonly dentists = computed<Bar[]>(() =>
    (this.current()?.dentists ?? []).map(({ fullName, occupancy }) => ({
      label: fullName,
      value: occupancy.rate ?? 0,
      text: percent(occupancy.rate),
    })),
  );
  protected readonly days = computed<Bar[]>(() =>
    (this.current()?.days ?? []).map(({ day, appointments }) => ({
      label: dayNames.find(([id]) => id === day)![1],
      value: appointments,
      text: String(appointments),
    })),
  );
  protected readonly hours = computed<Bar[]>(() =>
    (this.current()?.hours ?? []).map(({ hour, appointments }) => ({
      label: `${String(hour).padStart(2, '0')}:00`,
      value: appointments,
      text: String(appointments),
    })),
  );
  protected readonly busiestDay = computed(() => busiest(this.days()));
  protected readonly busiestHour = computed(() => busiest(this.hours()));

  protected readonly percent = percent;

  protected hoursOf(minutes: number): string {
    return Math.round(minutes / 60).toLocaleString('tr-TR');
  }

  private current(): Report | undefined {
    return this.report.hasValue() ? this.report.value() : undefined;
  }
}

function percent(rate: number | null): string {
  return rate === null
    ? 'Veri yok'
    : rate.toLocaleString('tr-TR', { style: 'percent', maximumFractionDigits: 0 });
}

/** All labels that share the top value, or nothing when there are no appointments. */
function busiest(bars: Bar[]): string {
  const top = Math.max(0, ...bars.map((bar) => bar.value));
  return bars
    .filter((bar) => top > 0 && bar.value === top)
    .map((bar) => bar.label)
    .join(', ');
}
