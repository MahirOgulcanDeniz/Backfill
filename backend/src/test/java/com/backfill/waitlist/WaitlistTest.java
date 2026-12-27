package com.backfill.waitlist;

import static com.backfill.support.ApiErrors.assertFailsWith;
import static org.assertj.core.api.Assertions.assertThat;

import com.backfill.appointment.AppointmentResponse;
import com.backfill.appointment.AvailabilityService;
import com.backfill.appointment.BookingService;
import com.backfill.catalog.Dentist;
import com.backfill.catalog.Treatment;
import com.backfill.common.ApiException;
import com.backfill.common.ErrorCode;
import com.backfill.support.IntegrationTest;
import com.backfill.user.User;
import com.backfill.waitlist.WaitlistDtos.EntryResponse;
import com.backfill.waitlist.WaitlistDtos.JoinRequest;
import com.backfill.waitlist.WaitlistDtos.OfferResponse;
import com.backfill.waitlist.WaitlistDtos.WaitingResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class WaitlistTest extends IntegrationTest {

    private static final Instant TWO_PM = at(MONDAY, "14:00");
    private static final Duration OFFER_TTL = Duration.ofMinutes(15);

    @Autowired
    private BookingService bookings;

    @Autowired
    private AvailabilityService availability;

    @Autowired
    private WaitlistService waitlist;

    @Autowired
    private OfferService offers;

    @Autowired
    private OfferExpiryJob expiryJob;

    @Autowired
    private PlatformTransactionManager transactions;

    private Treatment filling;
    private Dentist dentist;
    private User ayse;
    private User can;
    private User zeynep;
    private AppointmentResponse booked;

    @BeforeEach
    void setUp() {
        filling = data.treatment("Filling", 60);
        dentist = data.dentist("Dr. A", filling);
        ayse = data.patient("ayse");
        can = data.patient("can");
        zeynep = data.patient("zeynep");
        booked = data.book(ayse, dentist, filling, TWO_PM);
    }

    @Test
    void cancelledSlotIsHeldForTheFirstInLineAndHiddenFromEveryoneElse() {
        join(can, filling);
        join(zeynep, filling);

        cancel();

        OfferResponse offer = onlyOfferOf(can);
        assertThat(offer.startsAt()).isEqualTo(TWO_PM);
        assertThat(offer.secondsLeft()).isEqualTo(OFFER_TTL.toSeconds());
        assertThat(offers.openOffersOf(zeynep.getId())).isEmpty();
        assertThat(isPubliclyFree()).isFalse();
        assertFailsWith(ErrorCode.SLOT_TAKEN, () -> data.book(zeynep, dentist, filling, TWO_PM));
    }

    @Test
    void acceptingBooksTheSlotAndLeavesTheList() {
        join(can, filling);
        cancel();

        offers.accept(can.getId(), onlyOfferOf(can).id());

        assertThat(bookings.historyOf(can.getId())).singleElement()
                .satisfies(a -> assertThat(a.startsAt()).isEqualTo(TWO_PM));
        assertThat(waitlist.activeEntriesOf(can.getId())).isEmpty();
        assertThat(offers.openOffersOf(can.getId())).isEmpty();
    }

    @Test
    void decliningPassesTheSlotOnAndKeepsThePersonOnTheList() {
        join(can, filling);
        join(zeynep, filling);
        cancel();

        offers.decline(can.getId(), onlyOfferOf(can).id());

        assertThat(onlyOfferOf(zeynep).startsAt()).isEqualTo(TWO_PM);
        assertThat(waitlist.activeEntriesOf(can.getId())).hasSize(1);
        assertThat(isPubliclyFree()).isFalse();
    }

    @Test
    void slotOpensToEveryoneWhenTheQueueIsExhausted() {
        join(can, filling);
        cancel();

        offers.decline(can.getId(), onlyOfferOf(can).id());

        assertThat(offers.openOffersOf(can.getId())).isEmpty();
        assertThat(isPubliclyFree()).isTrue();
    }

    @Test
    void expiredOffersMoveToTheNextPerson() {
        join(can, filling);
        join(zeynep, filling);
        cancel();
        Long offerId = onlyOfferOf(can).id();

        clock.advance(OFFER_TTL.minusSeconds(1));
        expiryJob.expireDueOffers();
        assertThat(offers.openOffersOf(can.getId())).hasSize(1);

        clock.advance(Duration.ofSeconds(1));
        // too late, even though the job has not run
        assertFailsWith(ErrorCode.OFFER_EXPIRED, () -> offers.accept(can.getId(), offerId));

        expiryJob.expireDueOffers();
        assertThat(onlyOfferOf(zeynep).secondsLeft()).isEqualTo(OFFER_TTL.toSeconds());
        assertThat(waitlist.activeEntriesOf(can.getId())).hasSize(1);
        assertFailsWith(ErrorCode.OFFER_EXPIRED, () -> offers.accept(can.getId(), offerId));
    }

    @Test
    void nothingIsOfferedLessThanTwoHoursAhead() {
        join(can, filling);
        clock.set(TWO_PM.minus(Duration.ofHours(2)).plusSeconds(1));

        cancel();

        assertThat(offers.openOffersOf(can.getId())).isEmpty();
        assertThat(isPubliclyFree()).isTrue();
    }

    @Test
    void exactlyTwoHoursAheadIsStillOfferedButNotPassedOn() {
        join(can, filling);
        join(zeynep, filling);
        clock.set(TWO_PM.minus(Duration.ofHours(2)));
        cancel();
        assertThat(offers.openOffersOf(can.getId())).hasSize(1);

        clock.advance(OFFER_TTL);
        expiryJob.expireDueOffers();

        assertThat(offers.openOffersOf(zeynep.getId())).isEmpty();
        assertThat(isPubliclyFree()).isTrue();
    }

    @Test
    void unsuitablePeopleAreSkipped() {
        Treatment rootCanal = data.treatment("Root canal", 90);
        Treatment whitening = data.treatment("Whitening", 30);
        Dentist other = data.dentist("Dr. B", filling, rootCanal, whitening);

        User needsLonger = data.patient("needs-longer");
        join(needsLonger, rootCanal);
        User notOffered = data.patient("not-offered");
        join(notOffered, whitening);
        User otherDentist = data.patient("other-dentist");
        waitlist.join(otherDentist.getId(), new JoinRequest(filling.getId(), other.getId(), MONDAY, MONDAY));
        User otherDay = data.patient("other-day");
        waitlist.join(otherDay.getId(),
                new JoinRequest(filling.getId(), null, MONDAY.plusDays(1), MONDAY.plusDays(9)));
        User busy = data.patient("busy");
        join(busy, filling);
        data.book(busy, other, filling, at(MONDAY, "14:30"));
        join(ayse, filling);
        join(can, filling);

        cancel();

        assertThat(offers.openOffersOf(can.getId())).hasSize(1);
        assertThat(count("select count(*) from offer")).isEqualTo(1);
    }

    @Test
    void aPersonWithAnOpenOfferIsNotOfferedASecondSlot() {
        AppointmentResponse second = data.book(zeynep, dentist, filling, at(MONDAY, "16:00"));
        User emre = data.patient("emre");
        join(can, filling);
        join(emre, filling);

        cancel();
        bookings.cancelOwn(zeynep.getId(), second.id());

        assertThat(onlyOfferOf(can).startsAt()).isEqualTo(TWO_PM);
        assertThat(onlyOfferOf(emre).startsAt()).isEqualTo(at(MONDAY, "16:00"));
    }

    @Test
    void shorterTreatmentLeavesTheRestOfTheGapOpen() {
        Treatment checkup = data.treatment("Check-up", 30);
        jdbc.update("insert into dentist_treatment values (?, ?)", dentist.getId(), checkup.getId());
        join(can, checkup);

        cancel();

        assertThat(onlyOfferOf(can).endsAt()).isEqualTo(at(MONDAY, "14:30"));
        assertThat(data.book(zeynep, dentist, checkup, at(MONDAY, "14:30")).id()).isNotNull();
    }

    @Test
    void leavingTheListGivesUpTheOpenOffer() {
        EntryResponse entry = join(can, filling);
        join(zeynep, filling);
        cancel();

        waitlist.leave(can.getId(), entry.id());

        assertThat(waitlist.activeEntriesOf(can.getId())).isEmpty();
        assertThat(offers.openOffersOf(can.getId())).isEmpty();
        assertThat(offers.openOffersOf(zeynep.getId())).hasSize(1);
    }

    @Test
    void joiningTwiceForTheSameWishIsRejected() {
        join(can, filling);

        assertFailsWith(ErrorCode.ALREADY_ON_WAITLIST, () -> join(can, filling));
    }

    @Test
    void adminSeesTheQueueOfADayWithTheOpenOffer() {
        join(can, filling);
        join(zeynep, filling);
        cancel();

        List<WaitingResponse> queue = waitlist.waitingFor(MONDAY);

        assertThat(queue).extracting(WaitingResponse::patientName).containsExactly("can", "zeynep");
        assertThat(queue.getFirst().offeredSlot()).isEqualTo(TWO_PM);
        assertThat(queue.getFirst().secondsLeft()).isEqualTo(OFFER_TTL.toSeconds());
        assertThat(queue.getLast().heldAppointmentId()).isNull();
        assertThat(waitlist.waitingFor(MONDAY.plusDays(1))).isEmpty();
    }

    @Test
    void thereIsALimitOnOpenEntries() {
        for (int i = 0; i < 10; i++) {
            join(can, data.treatment("Treatment " + i, 30));
        }

        assertFailsWith(ErrorCode.WAITLIST_FULL, () -> join(can, filling));
    }

    @Test
    void absurdDatesAreRejected() {
        assertFailsWith(ErrorCode.VALIDATION_FAILED, () -> waitlist.join(can.getId(),
                new JoinRequest(filling.getId(), null, MONDAY, LocalDate.MAX)));
    }

    @Test
    void leavingFailsWhenAnOfferArrivesAtTheSameTime() throws Exception {
        EntryResponse entry = join(can, filling);

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<Boolean> left = new TransactionTemplate(transactions).execute(status -> {
                jdbc.queryForList("select id from app_user where id = ? for update", can.getId());
                Future<Boolean> leaving = executor.submit(succeeds(() -> waitlist.leave(can.getId(), entry.id())));
                awaitBlockedQuery();
                cancel();
                return leaving;
            });
            assertThat(left.get()).isFalse();
        }

        assertThat(offers.openOffersOf(can.getId())).hasSize(1);
        assertThat(waitlist.activeEntriesOf(can.getId())).hasSize(1);
    }

    @Test
    void offersAndEntriesOfOthersLookMissing() {
        EntryResponse entry = join(can, filling);
        cancel();
        Long offerId = onlyOfferOf(can).id();

        assertFailsWith(ErrorCode.NOT_FOUND, () -> offers.accept(zeynep.getId(), offerId));
        assertFailsWith(ErrorCode.NOT_FOUND, () -> offers.decline(zeynep.getId(), offerId));
        assertFailsWith(ErrorCode.NOT_FOUND, () -> waitlist.leave(zeynep.getId(), entry.id()));
    }

    // The deadline passes while both run, so either may win.
    @RepeatedTest(20)
    void acceptAndExpiryNeverBothSucceed() throws Exception {
        join(can, filling);
        join(zeynep, filling);
        cancel();
        Long offerId = onlyOfferOf(can).id();
        clock.advance(OFFER_TTL.minusMillis(1));

        List<Future<Boolean>> results = runTogether(List.of(
                succeeds(() -> offers.accept(can.getId(), offerId)),
                succeeds(() -> clock.advance(Duration.ofMillis(1))),
                succeeds(() -> expiryJob.expireDueOffers())));
        boolean accepted = results.getFirst().get();
        expiryJob.expireDueOffers();

        assertThat(statusOfOffer(offerId)).isEqualTo(accepted ? "ACCEPTED" : "EXPIRED");
        assertThat(offers.openOffersOf(zeynep.getId())).hasSize(accepted ? 0 : 1);
        assertThat(count("select count(*) from appointment where status in ('HELD', 'BOOKED')")).isEqualTo(1);
    }

    @RepeatedTest(5)
    void acceptAndDeclineNeverBothSucceed() throws Exception {
        join(can, filling);
        cancel();
        Long offerId = onlyOfferOf(can).id();

        List<Future<Boolean>> results = runTogether(List.of(
                succeeds(() -> offers.accept(can.getId(), offerId)),
                succeeds(() -> offers.decline(can.getId(), offerId))));

        assertThat(results.get(0).get()).isNotEqualTo(results.get(1).get());
        assertThat(isPubliclyFree()).isEqualTo(results.get(1).get());
    }

    // Two dentists free a slot at once while the same two people wait.
    @RepeatedTest(5)
    void simultaneousCancellationsReachDifferentPeople() throws Exception {
        Dentist second = data.dentist("Dr. B", filling);
        User emre = data.patient("emre");
        AppointmentResponse other = data.book(emre, second, filling, TWO_PM);
        join(can, filling);
        join(zeynep, filling);

        List<Future<Boolean>> results = runTogether(List.of(
                succeeds(this::cancel),
                succeeds(() -> bookings.cancelOwn(emre.getId(), other.id()))));

        assertThat(results.get(0).get()).isTrue();
        assertThat(results.get(1).get()).isTrue();
        assertThat(offers.openOffersOf(can.getId())).hasSize(1);
        assertThat(offers.openOffersOf(zeynep.getId())).hasSize(1);
    }

    // Both queues list the same two busy people, in opposite order.
    @RepeatedTest(20)
    void simultaneousCancellationsDoNotDeadlockOnTheSamePeople() throws Exception {
        Treatment cleaning = data.treatment("Cleaning", 60);
        Dentist second = data.dentist("Dr. B", filling, cleaning);
        User emre = data.patient("emre");
        AppointmentResponse other = data.book(emre, second, filling, TWO_PM);
        data.book(can, data.dentist("Dr. C", filling), filling, TWO_PM);
        data.book(zeynep, data.dentist("Dr. D", filling), filling, TWO_PM);
        waitlist.join(can.getId(), new JoinRequest(filling.getId(), dentist.getId(), MONDAY, MONDAY));
        join(zeynep, filling);
        clock.advance(Duration.ofMillis(1));
        waitlist.join(can.getId(), new JoinRequest(cleaning.getId(), second.getId(), MONDAY, MONDAY));

        List<Future<Boolean>> results = runTogether(List.of(
                succeeds(this::cancel),
                succeeds(() -> bookings.cancelOwn(emre.getId(), other.id()))));

        assertThat(results.get(0).get()).isTrue();
        assertThat(results.get(1).get()).isTrue();
    }

    private EntryResponse join(User patient, Treatment treatment) {
        clock.advance(Duration.ofMillis(1));
        return waitlist.join(patient.getId(), new JoinRequest(treatment.getId(), null, MONDAY, MONDAY));
    }

    private void cancel() {
        bookings.cancelOwn(ayse.getId(), booked.id());
    }

    private OfferResponse onlyOfferOf(User patient) {
        List<OfferResponse> open = offers.openOffersOf(patient.getId());
        assertThat(open).hasSize(1);
        return open.getFirst();
    }

    private boolean isPubliclyFree() {
        return availability.freeSlots(dentist.getId(), filling.getId(), MONDAY).stream()
                .anyMatch(slot -> slot.startsAt().equals(TWO_PM));
    }

    private String statusOfOffer(Long offerId) {
        return jdbc.queryForObject("select status from offer where id = ?", String.class, offerId);
    }

    private static Callable<Boolean> succeeds(Runnable action) {
        return () -> {
            try {
                action.run();
                return true;
            } catch (ApiException ex) {
                return false;
            }
        };
    }
}
