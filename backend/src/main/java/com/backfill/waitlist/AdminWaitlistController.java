package com.backfill.waitlist;

import com.backfill.waitlist.WaitlistDtos.WaitingResponse;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AdminWaitlistController {

    private final WaitlistService waitlist;

    AdminWaitlistController(WaitlistService waitlist) {
        this.waitlist = waitlist;
    }

    @GetMapping("/api/admin/waitlist")
    List<WaitingResponse> waiting(@RequestParam LocalDate date) {
        return waitlist.waitingFor(date);
    }
}
