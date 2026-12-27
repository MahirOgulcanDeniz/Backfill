import { formatClinic } from '../../core/clinic-time';
import { Appointment, OpenHours, Slot } from '../../core/models';

/** Minutes since midnight. */
interface Span {
  start: number;
  end: number;
}

export interface Column {
  id: number;
  name: string;
  closed: Span[];
  blocks: (Span & { appointment: Appointment })[];
}

export interface DayLayout extends Span {
  hours: number[];
  columns: Column[];
}

export function layoutDay(openHours: OpenHours[], appointments: Appointment[]): DayLayout {
  const blocks = appointments
    .filter(({ status }) => status !== 'CANCELLED' && status !== 'RELEASED')
    .map((appointment) => ({ appointment, ...spanOf(appointment) }));
  const open = new Map(openHours.map((day) => [day.dentistId, day.ranges.map(spanOf)]));

  const spans = [...blocks, ...[...open.values()].flat()];
  const start = 60 * Math.floor(Math.min(...spans.map((s) => s.start), 9 * 60) / 60);
  const end = 60 * Math.ceil(Math.max(...spans.map((s) => s.end), start + 60) / 60);

  // A dentist who has been deactivated can still have appointments.
  const names = new Map<number, string>([
    ...openHours.map((day): [number, string] => [day.dentistId, day.dentistName]),
    ...blocks.map(({ appointment: a }): [number, string] => [a.dentistId, a.dentistName]),
  ]);

  return {
    start,
    end,
    hours: Array.from({ length: (end - start) / 60 }, (_, i) => start / 60 + i),
    columns: [...names].map(([id, name]) => ({
      id,
      name,
      closed: gaps(open.get(id) ?? [], start, end),
      blocks: blocks.filter((block) => block.appointment.dentistId === id),
    })),
  };
}

function spanOf(slot: Slot): Span {
  const [hours, minutes] = formatClinic(slot.startsAt, 'time').split(':').map(Number);
  const start = hours * 60 + minutes;
  const length = new Date(slot.endsAt).getTime() - new Date(slot.startsAt).getTime();
  return { start, end: start + length / 60_000 };
}

function gaps(open: Span[], start: number, end: number): Span[] {
  const result: Span[] = [];
  let cursor = start;
  for (const range of [...open, { start: end, end }]) {
    if (range.start > cursor) {
      result.push({ start: cursor, end: range.start });
    }
    cursor = range.end;
  }
  return result;
}
