import { Component, computed, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { SessionService } from './core/session.service';

const patientLinks = [
  { path: '/randevu-al', label: 'Randevu al' },
  { path: '/randevularim', label: 'Randevularım' },
];
const adminLinks = [
  { path: '/yonetim/randevular', label: 'Randevular' },
  { path: '/yonetim/hekimler', label: 'Hekimler' },
  { path: '/yonetim/hizmetler', label: 'Hizmetler' },
  { path: '/yonetim/saatler', label: 'Saatler' },
  { path: '/yonetim/izinler', label: 'İzinler' },
  { path: '/raporlar', label: 'Raporlar' },
];

@Component({
  selector: 'app-root',
  imports: [RouterLink, RouterLinkActive, RouterOutlet],
  template: `
    @if (session.current(); as user) {
      <header class="app-header">
        <a class="brand" routerLink="/">backfill</a>
        <nav aria-label="Ana menü">
          @for (link of links(); track link.path) {
            <a [routerLink]="link.path" routerLinkActive="active" ariaCurrentWhenActive="page">
              {{ link.label }}
            </a>
          }
        </nav>
        <span class="user">{{ user.fullName }}</span>
        <button type="button" class="sign-out" (click)="session.signOut()">Çıkış yap</button>
      </header>
    }
    <main><router-outlet /></main>
  `,
  styles: `
    header {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0 1.5rem;
      min-height: 3rem;
      padding: 0 var(--side);
      border-bottom: 1px solid var(--ink);
    }
    .brand {
      padding: 0.6rem 0;
      color: var(--ink);
      font-size: 1.15rem;
      font-weight: 700;
      text-decoration: none;
    }
    nav {
      display: flex;
      gap: 1.25rem;
      margin-right: auto;
      overflow-x: auto;
      scrollbar-width: none;
    }
    nav a {
      padding: 0.7rem 0;
      border-bottom: 3px solid transparent;
      color: var(--ink);
      text-decoration: none;
      white-space: nowrap;
    }
    nav a:hover {
      border-color: var(--line-strong);
    }
    nav a.active {
      border-color: var(--ink);
      font-weight: 700;
    }
    .user {
      color: var(--ink-soft);
    }
    .sign-out {
      padding: 0.6rem 0;
      border: 0;
      background: none;
      color: var(--wine);
      font: inherit;
      text-decoration: underline;
      cursor: pointer;
    }
    @media (max-width: 56rem) {
      nav {
        order: 1;
        width: 100%;
      }
      .user {
        margin-left: auto;
      }
    }
  `,
})
export class App {
  protected readonly session = inject(SessionService);
  protected readonly links = computed(() => (this.session.isAdmin() ? adminLinks : patientLinks));
}
