package com.gymdesk.reports.api;

import com.gymdesk.reports.application.ReportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Reporting endpoints. */
@RestController
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/orgs/{orgId}/reports/summary")
    public ReportSummaryDto summary(@PathVariable("orgId") String orgId) {
        return reportService.summary(orgId);
    }
}
