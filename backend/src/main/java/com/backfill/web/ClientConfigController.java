package com.backfill.web;

import com.backfill.config.BackfillProperties;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirements
class ClientConfigController {

    record ClientConfig(boolean demoMode) {
    }

    private final BackfillProperties properties;

    ClientConfigController(BackfillProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/api/config")
    ClientConfig config() {
        return new ClientConfig(properties.demoMode());
    }
}
