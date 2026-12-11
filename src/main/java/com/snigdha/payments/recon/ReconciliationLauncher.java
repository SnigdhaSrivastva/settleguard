package com.snigdha.payments.recon;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;

/** Starts the reconciliation job: every night for the previous day, or on demand via the API. */
@Component
public class ReconciliationLauncher {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationLauncher.class);

    private final JobLauncher jobLauncher;
    private final Job reconciliationJob;

    public ReconciliationLauncher(JobLauncher jobLauncher, Job settlementReconciliationJob) {
        this.jobLauncher = jobLauncher;
        this.reconciliationJob = settlementReconciliationJob;
    }

    /** 01:00 UTC by default: the clearing house delivers the previous day's file overnight. */
    @Scheduled(cron = "${app.recon.cron:0 0 1 * * *}", zone = "UTC")
    public void runNightly() {
        LocalDate yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        try {
            run(yesterday);
        } catch (Exception e) {
            log.error("Nightly reconciliation for {} could not start", yesterday, e);
        }
    }

    public JobExecution run(LocalDate runDate) throws Exception {
        JobParameters params = new JobParametersBuilder()
                .addLocalDate(ReconciliationJobConfig.RUN_DATE, runDate)
                // Makes every launch a new job instance, so a date can be reconciled again
                .addLong("launchedAt", System.currentTimeMillis())
                .toJobParameters();
        JobExecution execution = jobLauncher.run(reconciliationJob, params);
        log.info("Reconciliation for {} ended with status {}", runDate, execution.getStatus());
        return execution;
    }
}
