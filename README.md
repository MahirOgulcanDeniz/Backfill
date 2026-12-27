# backfill

An online appointment system for dental clinics. When a patient cancels, the slot is not lost: it is offered to the first suitable person on the waitlist for a limited time, and moves on to the next one if it is not accepted.

![A timed offer shown to a patient on the waitlist](docs/screenshots/offer.jpg)

The interface is in Turkish and works on phones too.

## Try it

[Start the app](#running-the-app) in demo mode, then:

1. Enter as **Hasta Ayşe** and cancel an upcoming appointment.
2. Sign out and enter as **Hasta Can**. The free slot is waiting with a countdown.
3. Accept it to confirm the appointment. If you decline or let the time run out, the slot goes to the next person.
4. Enter as **Admin** to see the day schedule, the waitlist and the number of recovered appointments.

Registration is closed in demo mode. All people are fictional and the data is reset every hour.

![Day schedule for the admin: dentists, an offered slot and the people waiting](docs/screenshots/schedule.jpg)

| Sign-in | Reports |
| --- | --- |
| ![Demo accounts](docs/screenshots/sign-in.jpg) | ![Occupancy, cancellations and recovered appointments](docs/screenshots/reports.jpg) |

## How is double booking prevented?

Two people can see the same free slot and click at the same moment. Checking first and saving afterwards is not enough, because both requests see a free slot. There are two layers of protection.

**1. Locking the dentist's row.** Everything that changes a dentist's calendar (booking, cancelling, offers, time off, working hours) first locks that dentist's row and only then reads the calendar. Requests for the same dentist wait for each other: the second one sees the first appointment and gets `409 SLOT_TAKEN`. Bookings with different dentists do not block each other.

**2. A PostgreSQL `EXCLUDE` constraint.** Even if the code has a bug, the database rejects overlapping appointments:

```sql
CONSTRAINT appointment_dentist_no_overlap EXCLUDE USING gist (
    dentist_id WITH =,
    tstzrange(starts_at, ends_at, '[)') WITH &&
) WHERE (status IN ('HELD', 'BOOKED'))
```

The range is half-open, so 14:00-14:30 and 14:30-15:00 do not overlap. Patients have the same constraint.

[`BookingServiceTest`](backend/src/test/java/com/backfill/appointment/BookingServiceTest.java) sends 20 simultaneous requests for one slot to a real PostgreSQL: exactly 1 succeeds and 19 get `SLOT_TAKEN`. A double click by the same patient is not an error, it returns the first appointment.

## How does the waitlist work?

```mermaid
stateDiagram-v2
    [*] --> BOOKED: booked
    [*] --> HELD: free slot offered
    HELD --> BOOKED: accepted
    HELD --> RELEASED: declined or expired
    BOOKED --> CANCELLED: cancelled
    BOOKED --> NO_SHOW: did not come
```

- Cancelling and holding the slot for the next person happen in **the same transaction**, so nobody can take the slot in between.
- Accepting, declining and expiring take the same dentist lock. If they race, the first one wins and the other sees the new state.
- A job closes expired offers every 30 seconds. Accepting checks the time again, so a late answer is refused even if the job is behind.
- If two dentists get a free slot at the same moment, one person does not receive both. A PostgreSQL advisory lock hands out offers one at a time.
- If the appointment is less than 2 hours away, or nobody suitable is waiting, the slot is open to everyone.

The selection rules are in [`SlotRefiller`](backend/src/main/java/com/backfill/waitlist/SlotRefiller.java).

## Tech stack

| Layer | Used |
| --- | --- |
| Backend | Java 21, Spring Boot 4, Spring Data JPA, Spring Security (JWT), Flyway |
| Database | PostgreSQL 17 |
| Frontend | Angular 22, Angular Material |
| Tests | JUnit, Testcontainers, Vitest |
| Other | springdoc (Swagger), Docker, GitHub Actions |

It is a single Spring Boot application that also serves the Angular build. Packages are split by topic, not by layer: `catalog`, `schedule`, `appointment`, `waitlist`, `report`, `auth`, `demo`.

## Running the app

You only need Docker.

```bash
cp .env.example .env   # set POSTGRES_PASSWORD and JWT_SECRET
docker compose up --build
```

- App: http://localhost:8080
- API docs: http://localhost:8080/swagger-ui.html

### Settings

| Variable | Meaning |
| --- | --- |
| `SPRING_DATASOURCE_URL`, `_USERNAME`, `_PASSWORD` | PostgreSQL connection (`jdbc:postgresql://...`) |
| `JWT_SECRET` | Key that signs the tokens, at least 32 characters |
| `DEMO_MODE` | `true`: one-click sign-in, sample data, no registration. The app refuses to start on a database with real users. Default `false`, `.env.example` sets `true` |
| `OFFER_TTL` | How long an offer stays open. Default `15m`, `2m` in `.env.example` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Create the administrator outside demo mode. The password needs at least 8 characters |

### Development

```bash
docker compose up -d --build        # API and database
npm --prefix frontend ci
npm --prefix frontend start         # http://localhost:4200, forwards /api to port 8080
```

### Tests

```bash
cd backend && ./mvnw test           # needs Java 21 and a running Docker
cd frontend && npm test
```

Code that depends on time uses a `Clock`. The tests move it forward, so none of them waits for real time to pass.

## Security

- Passwords are stored as BCrypt hashes. Repeated failed sign-ins are blocked for a while.
- Roles and ownership are checked in the backend. Someone else's record returns `404`, not `403`, so its existence is not revealed.
- Tokens are valid for 60 minutes and kept in `sessionStorage`. There is no refresh token.
- Errors use `ProblemDetail` with a stable `code`, such as `SLOT_TAKEN` or `OFFER_EXPIRED`.
- Secrets are read from environment variables and are never stored in the repository.

## Known limits

- Past working hours are not kept. Past occupancy is computed with today's hours.
- Offers are shown only inside the app, no SMS or e-mail is sent.
- A gap is as long as the cancelled appointment. It is not merged with free time next to it to fit a longer treatment.
