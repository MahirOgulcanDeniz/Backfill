package com.backfill.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backfill.appointment.BookingService;
import com.backfill.support.IntegrationTest;
import com.backfill.waitlist.OfferService;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@TestPropertySource(properties = "backfill.demo-mode=true")
class DemoModeTest extends IntegrationTest {

    @Autowired
    private DemoResetJob resetJob;

    @Autowired
    private BookingService bookings;

    @Autowired
    private OfferService offerService;

    @Autowired
    private PlatformTransactionManager transactions;

    @BeforeEach
    void seed() {
        jdbc.update("update demo_state set last_reset_at = null");
        resetJob.resetIfStale();
    }

    @Test
    void visitorsEnterWithOneClick() throws Exception {
        for (DemoAccount account : DemoAccount.values()) {
            mvc.perform(post("/api/auth/demo").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"account\": \"" + account + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.token").isNotEmpty())
                    .andExpect(jsonPath("$.role").value(account.role().name()));
        }
    }

    @Test
    void registrationIsClosed() throws Exception {
        mvc.perform(get("/api/config")).andExpect(jsonPath("$.demoMode").value(true));
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"A\", \"email\": \"a@example.com\", \"password\": \"12345678\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REGISTRATION_DISABLED"));
    }

    @Test
    void passwordsAreNotAccepted() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"admin@demo.invalid\", \"password\": \"12345678\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void refusesToStartOnADatabaseWithRealPeople() {
        resetJob.refuseRealData();

        data.patient("ayse");

        assertThatIllegalStateException().isThrownBy(resetJob::refuseRealData);
    }

    @Test
    void resetGivesWayToARunningRequestAndSucceedsLater() throws Exception {
        clock.advance(Duration.ofHours(1));
        jdbc.update("update treatment set name = 'changed by a visitor'");

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> reset = new TransactionTemplate(transactions).execute(status -> {
                jdbc.queryForList("select id from appointment limit 1");
                Future<?> running = executor.submit(resetJob::resetIfStale);
                awaitBlockedQuery();
                jdbc.queryForList("select id from dentist order by id limit 1 for update");
                return running;
            });
            reset.get();
        }
        assertThat(count("select count(*) from treatment where name = 'changed by a visitor'")).isEqualTo(5);

        resetJob.resetIfStale();
        assertThat(count("select count(*) from treatment where name = 'changed by a visitor'")).isZero();
    }

    @Test
    void ayseHasAppointmentsSheCanCancel() {
        assertThat(count("""
                select count(*) from appointment a join app_user u on u.id = a.patient_id
                where u.email = ? and a.status = 'BOOKED' and a.starts_at > ?::timestamptz""",
                DemoAccount.AYSE.email(), clock.instant().plus(Duration.ofHours(24)).toString())).isEqualTo(3);
    }

    @Test
    void cancellingAnyOfAysesAppointmentsMakesAnOfferToCan() {
        for (Long id : jdbc.queryForList("""
                select a.id from appointment a join app_user u on u.id = a.patient_id
                where u.email = ? and a.status = 'BOOKED'""", Long.class, DemoAccount.AYSE.email())) {
            bookings.cancelAny(id);
            List<Long> offers = jdbc.queryForList("""
                    select o.id from offer o join app_user u on u.id = o.patient_id
                    where u.email = ? and o.source_appointment_id = ? and o.status = 'PENDING'""",
                    Long.class, DemoAccount.CAN.email(), id);
            assertThat(offers).hasSize(1);
            offerService.accept(canId(), offers.getFirst());
        }
    }

    private Long canId() {
        return jdbc.queryForObject("select id from app_user where email = ?", Long.class, DemoAccount.CAN.email());
    }

    @Test
    void dataIsResetOnlyWhenItIsAnHourOld() {
        jdbc.update("update treatment set name = 'changed by a visitor'");

        clock.advance(Duration.ofMinutes(59));
        resetJob.resetIfStale();
        assertThat(count("select count(*) from treatment where name = 'changed by a visitor'")).isEqualTo(5);

        clock.advance(Duration.ofMinutes(1));
        resetJob.resetIfStale();
        assertThat(count("select count(*) from treatment where name = 'changed by a visitor'")).isZero();
        assertThat(count("select count(*) from app_user")).isEqualTo(13);
    }
}
