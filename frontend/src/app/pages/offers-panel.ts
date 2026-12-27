import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import {
  EMPTY,
  Subject,
  catchError,
  exhaustMap,
  interval,
  startWith,
  switchMap,
  timer,
} from 'rxjs';
import { ClinicPipe } from '../core/clinic-time';
import { Offer } from '../core/models';
import { Notifier } from '../core/notifier';

const POLL_INTERVAL_MS = 10_000;

interface TimedOffer extends Offer {
  /** On the browser's clock, derived from the seconds the server reported. */
  deadline: number;
  total: number;
}

/** Polls for offers and counts down the time left to answer. */
@Component({
  selector: 'app-offers',
  imports: [ClinicPipe, MatButtonModule],
  template: `
    @for (offer of open(); track offer.id) {
      <article>
        <div class="gap">
          <h2>Bu saat senin için ayrıldı</h2>
          <p class="when">{{ offer.startsAt | clinic }}</p>
          <p>{{ offer.treatmentName }}, {{ offer.dentistName }}</p>
        </div>
        <div class="answer">
          <p role="timer">
            Yanıtlamak için <strong>{{ offer.clock }}</strong>
          </p>
          <div class="bar"><span [style.transform]="offer.scale"></span></div>
          <div class="actions">
            <button matButton="filled" [disabled]="busy()" (click)="answer(offer, 'accept')">
              Kabul et
            </button>
            <button matButton [disabled]="busy()" (click)="answer(offer, 'decline')">Reddet</button>
          </div>
        </div>
      </article>
    }
    <p class="announcement" aria-live="polite">
      {{ open().length > 0 ? 'Yeni bir randevu teklifin var.' : '' }}
    </p>
  `,
  styles: `
    article {
      display: grid;
      border-radius: 10px;
      overflow: hidden;
      background: var(--surface);
      border: 2px solid var(--wax);
    }
    .gap {
      display: grid;
      align-content: center;
      gap: 0.25rem;
      padding: 1.25rem;
      background: var(--wax);
      color: #4d0d1f;
    }
    .when {
      font: 700 1.5rem/1.2 var(--display);
      letter-spacing: -0.02em;
    }
    .answer {
      display: grid;
      align-content: center;
      gap: 0.75rem;
      padding: 1.25rem;
    }
    .answer strong {
      font-size: 1.25rem;
      font-variant-numeric: tabular-nums;
    }
    .bar {
      height: 8px;
      border-radius: 4px;
      overflow: hidden;
      background: var(--wax-wash);
    }
    .bar span {
      display: block;
      height: 100%;
      background: var(--wax-ink);
      transform-origin: left;
      transition: transform 1s linear;
    }
    .announcement {
      position: absolute;
      width: 1px;
      height: 1px;
      overflow: hidden;
      clip-path: inset(50%);
    }
    @media (min-width: 48rem) {
      article {
        grid-template-columns: 1.3fr 1fr;
      }
    }
  `,
})
export class OffersPanel {
  private readonly http = inject(HttpClient);
  private readonly notifier = inject(Notifier);
  private readonly refresh = new Subject<void>();
  private readonly offers = signal<TimedOffer[]>([]);
  private readonly now = signal(Date.now());

  /** An offer was accepted or declined, so appointments and waitlist may have changed. */
  readonly answered = output<void>();
  protected readonly busy = signal(false);
  protected readonly open = computed(() =>
    this.offers()
      .map((offer) => {
        const seconds = Math.max(0, Math.ceil((offer.deadline - this.now()) / 1000));
        return {
          ...offer,
          seconds,
          clock: `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`,
          scale: `scaleX(${Math.min(1, seconds / offer.total)})`,
        };
      })
      .filter((offer) => offer.seconds > 0),
  );

  constructor() {
    const poll = timer(0, POLL_INTERVAL_MS).pipe(
      // A failed poll is not worth a message; the next one is only seconds away.
      exhaustMap(() => this.http.get<Offer[]>('/api/offers').pipe(catchError(() => EMPTY))),
    );
    this.refresh
      .pipe(
        startWith(undefined),
        switchMap(() => poll),
        takeUntilDestroyed(),
      )
      .subscribe((offers) => this.show(offers));
    interval(1000)
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.now.set(Date.now()));
  }

  protected answer(offer: Offer, answer: 'accept' | 'decline'): void {
    this.busy.set(true);
    this.http.post(`/api/offers/${offer.id}/${answer}`, null).subscribe({
      next: () => {
        this.notifier.show(
          answer === 'accept'
            ? 'Teklifi kabul ettin, randevun kesinleşti.'
            : 'Teklifi reddettin. Bekleme listesindeki yerin duruyor.',
        );
        this.finish(offer);
      },
      error: (error: unknown) => {
        this.notifier.error(error);
        this.finish(offer);
      },
    });
  }

  private finish(offer: Offer): void {
    this.busy.set(false);
    this.offers.update((offers) => offers.filter((o) => o.id !== offer.id));
    this.refresh.next();
    this.answered.emit();
  }

  private show(offers: Offer[]): void {
    const now = Date.now();
    const known = new Map(this.offers().map((offer) => [offer.id, offer]));
    this.now.set(now);
    this.offers.set(
      offers.map((offer) => ({
        ...offer,
        deadline: now + offer.secondsLeft * 1000,
        total: known.get(offer.id)?.total ?? Math.max(1, offer.secondsLeft),
      })),
    );
  }
}
