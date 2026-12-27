package com.backfill.report;

import java.time.LocalDate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ReportController {

    private final ReportService reports;

    ReportController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/api/admin/reports")
    ReportResponse report(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return reports.report(from, to);
    }
}
