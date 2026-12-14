package lk.medicineavailability.report.web;

import jakarta.validation.Valid;
import java.net.URI;
import lk.medicineavailability.report.ReportRequest;
import lk.medicineavailability.report.ReportResponse;
import lk.medicineavailability.report.ReportService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
class ReportController {

    private final ReportService reportService;

    ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping
    ResponseEntity<ReportResponse> submit(@Valid @RequestBody ReportRequest request) {
        ReportResponse response = reportService.submit(request);
        return ResponseEntity.created(URI.create("/api/v1/reports/" + response.id())).body(response);
    }
}
