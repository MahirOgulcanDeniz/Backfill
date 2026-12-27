package com.backfill.auth;

import com.backfill.config.BackfillProperties;
import com.backfill.user.Role;
import com.backfill.user.User;
import com.backfill.user.UserRepository;
import java.time.Clock;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Registration only creates patients, so the first administrator comes from the environment. */
@Component
class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final BackfillProperties properties;
    private final Clock clock;

    AdminBootstrap(UserRepository users, PasswordEncoder passwordEncoder, BackfillProperties properties,
            Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (properties.demoMode() || !StringUtils.hasText(properties.adminEmail())) {
            return;
        }
        String email = properties.adminEmail().strip().toLowerCase(Locale.ROOT);
        Optional<User> existing = users.findByEmail(email);
        if (existing.isEmpty()) {
            users.save(new User(email, passwordEncoder.encode(properties.adminPassword()), "Admin", Role.ADMIN,
                    clock.instant()));
            log.info("Created the administrator from ADMIN_EMAIL");
        } else if (existing.get().getRole() != Role.ADMIN) {
            log.warn("ADMIN_EMAIL belongs to a patient, no administrator was created");
        }
    }
}
