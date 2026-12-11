package com.snigdha.payments.recon;

import org.springframework.batch.core.JobExecution;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/recon")
public class ReconciliationController {

    private final ReconciliationLauncher launcher;
    private final ReconResultRepository results;

    public ReconciliationController(ReconciliationLauncher launcher, ReconResultRepository results) {
        this.launcher = launcher;
        this.results = results;
    }

    /** Runs reconciliation now for one date, e.g. POST /api/recon/runs?date=2026-12-11 */
    @PostMapping("/runs")
    @PreAuthorize("hasRole('PAYMENTS_APPROVER')")
    public Map<String, Object> run(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date)
            throws Exception {
        JobExecution execution = launcher.run(date);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("date", date.toString());
        body.put("status", execution.getStatus().toString());
        body.put("exitDescription", execution.getExitStatus().getExitDescription());
        body.put("summary", summary(date));
        return body;
    }

    @GetMapping("/results")
    public List<ReconResult> results(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return results.findByRunDateOrderByTypeAscReferenceAsc(date);
    }

    private Map<String, Long> summary(LocalDate date) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (ReconResult.Type type : ReconResult.Type.values()) {
            counts.put(type.name(), results.countByRunDateAndType(date, type));
        }
        return counts;
    }
}
