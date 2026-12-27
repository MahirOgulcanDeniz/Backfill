package com.backfill.schedule;

import com.backfill.schedule.ScheduleDtos.OpenHoursResponse;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AdminOpenHoursController {

    private final ScheduleService schedule;

    AdminOpenHoursController(ScheduleService schedule) {
        this.schedule = schedule;
    }

    @GetMapping("/api/admin/open-hours")
    List<OpenHoursResponse> openHours(@RequestParam LocalDate date) {
        return schedule.openHours(date);
    }
}
