package com.backfill.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.backfill.config.BackfillProperties;
import com.backfill.support.IntegrationTest;
import com.backfill.user.Role;
import com.backfill.user.User;
import com.backfill.user.UserRepository;
import jakarta.validation.Validator;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminBootstrapTest extends IntegrationTest {

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Validator validator;

    @Test
    void createsTheConfiguredAdminEvenIfAnotherAdminExists() {
        data.admin();

        start("Owner@Example.com");
        start("Owner@Example.com");

        User owner = users.findByEmail("owner@example.com").orElseThrow();
        assertThat(owner.getRole()).isEqualTo(Role.ADMIN);
        assertThat(count("select count(*) from app_user")).isEqualTo(2);
    }

    @Test
    void doesNotPromoteAnExistingPatient() {
        data.patient("ayse");

        start("ayse@example.com");

        assertThat(users.findByEmail("ayse@example.com").orElseThrow().getRole()).isEqualTo(Role.PATIENT);
    }

    @Test
    void adminPasswordFollowsTheRulesOfTheSignInForm() {
        assertThat(isValid("owner@example.com", "correct-horse")).isTrue();
        assertThat(isValid("owner@example.com", "short")).isFalse();
        assertThat(isValid("owner@example.com", "ş".repeat(37))).isFalse();
        assertThat(isValid("", "")).isTrue();
    }

    private boolean isValid(String email, String password) {
        return validator.validate(properties(email, password)).isEmpty();
    }

    private void start(String adminEmail) {
        new AdminBootstrap(users, passwordEncoder, properties(adminEmail, "correct-horse"), clock).run(null);
    }

    private static BackfillProperties properties(String adminEmail, String adminPassword) {
        return new BackfillProperties("x".repeat(32), Duration.ofHours(1), Duration.ofMinutes(15),
                Duration.ofHours(2), false, adminEmail, adminPassword);
    }
}
