import { Appointment, OpenHours } from '../../core/models';
import { layoutDay } from './day-layout';

const at = (time: string) => `2030-01-07T${time}:00+03:00`;

const dentist: OpenHours = {
  dentistId: 1,
  dentistName: 'Dr. A',
  ranges: [
    { startsAt: at('09:00'), endsAt: at('12:30') },
    { startsAt: at('13:30'), endsAt: at('17:30') },
  ],
};

const appointment = (patch: Partial<Appointment>): Appointment => ({
  id: 1,
  dentistId: 1,
  dentistName: 'Dr. A',
  patientName: 'Can',
  treatmentName: 'Dolgu',
  startsAt: at('10:00'),
  endsAt: at('11:00'),
  status: 'BOOKED',
  ...patch,
});

describe('layoutDay', () => {
  it('covers full hours and marks the time outside working hours as closed', () => {
    const day = layoutDay([dentist], []);

    expect([day.start, day.end]).toEqual([9 * 60, 18 * 60]);
    expect(day.columns[0].closed).toEqual([
      { start: 12 * 60 + 30, end: 13 * 60 + 30 },
      { start: 17 * 60 + 30, end: 18 * 60 },
    ]);
  });

  it('leaves out cancelled appointments, so the new one is alone in the slot', () => {
    const day = layoutDay(
      [dentist],
      [appointment({ status: 'CANCELLED' }), appointment({ id: 2, status: 'HELD' })],
    );

    expect(day.columns[0].blocks.map((block) => block.appointment.id)).toEqual([2]);
    expect(day.columns[0].blocks[0].start).toBe(10 * 60);
  });

  it('still shows appointments of a dentist who is no longer active', () => {
    const day = layoutDay([dentist], [appointment({ dentistId: 2, dentistName: 'Dr. B' })]);

    expect(day.columns.map((column) => column.name)).toEqual(['Dr. A', 'Dr. B']);
    expect(day.columns[1].blocks).toHaveLength(1);
  });

  it('copes with a day on which nobody works', () => {
    const day = layoutDay([{ ...dentist, ranges: [] }], []);

    expect(day.hours).toEqual([9]);
  });
});
