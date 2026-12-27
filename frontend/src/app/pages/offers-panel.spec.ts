import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { OffersPanel } from './offers-panel';

const offer = {
  id: 7,
  treatmentName: 'Dolgu',
  dentistName: 'Dr. A',
  startsAt: '2030-01-07T11:00:00Z',
  endsAt: '2030-01-07T12:00:00Z',
  secondsLeft: 90,
};

describe('OffersPanel', () => {
  let fixture: ComponentFixture<OffersPanel>;
  let backend: HttpTestingController;

  beforeEach(async () => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(OffersPanel);
    backend = TestBed.inject(HttpTestingController);
    vi.advanceTimersByTime(0);
    backend.expectOne('/api/offers').flush([offer]);
    fixture.detectChanges();
  });

  afterEach(() => {
    fixture.destroy();
    vi.useRealTimers();
  });

  const text = () => (fixture.nativeElement as HTMLElement).textContent;

  it('counts down and hides the offer once the time is up', () => {
    expect(text()).toContain('1 dakika 30 saniye');

    vi.advanceTimersByTime(5000);
    fixture.detectChanges();
    expect(text()).toContain('1 dakika 25 saniye');

    vi.advanceTimersByTime(85_000);
    fixture.detectChanges();
    expect(text()).not.toContain('Kabul et');
  });

  it('asks again every ten seconds', () => {
    vi.advanceTimersByTime(9999);
    backend.expectNone('/api/offers');
    vi.advanceTimersByTime(1);
    backend.expectOne('/api/offers').flush([]);
    fixture.detectChanges();
    expect(text()).not.toContain('Kabul et');
  });

  it('ignores a poll that was already under way when the offer was answered', () => {
    vi.advanceTimersByTime(10_000);
    const stale = backend.expectOne('/api/offers');

    (fixture.nativeElement as HTMLElement).querySelector('button')!.click();
    backend.expectOne('/api/offers/7/accept').flush(null);
    vi.advanceTimersByTime(0);

    expect(stale.cancelled).toBe(true);
    backend.expectOne('/api/offers').flush([]);
    fixture.detectChanges();
    expect(text()).not.toContain('Kabul et');
  });
});
