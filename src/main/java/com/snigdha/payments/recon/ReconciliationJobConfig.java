package com.snigdha.payments.recon;

import com.snigdha.payments.domain.Payment;
import com.snigdha.payments.domain.PaymentStatus;
import com.snigdha.payments.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.batch.item.ItemWriter;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.batch.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.transaction.PlatformTransactionManager;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Nightly settlement reconciliation: checks that what the clearing house says it settled
 * matches what our DB2 ledger says we settled.
 *
 * <ol>
 *   <li>clearPreviousResults - deletes earlier results for the date so a re-run is clean</li>
 *   <li>matchSettlementFile - chunk step: reads settlement-YYYY-MM-DD.csv, matches every line
 *       against the ledger, writes a RECON_RESULT row per line (up to 10 malformed lines are
 *       skipped and logged instead of failing the run)</li>
 *   <li>findMissingInFile - flags payments we settled that day that the bank's file omits,
 *       then logs a summary of the breaks</li>
 * </ol>
 */
@Configuration
public class ReconciliationJobConfig {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationJobConfig.class);

    public static final String JOB_NAME = "settlementReconciliation";
    public static final String RUN_DATE = "runDate";

    static final int CHUNK_SIZE = 100;
    static final int SKIP_LIMIT = 10;

    @Bean
    public Job settlementReconciliationJob(JobRepository jobRepository,
                                           Step clearPreviousResults,
                                           Step matchSettlementFile,
                                           Step findMissingInFile) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .start(clearPreviousResults)
                .next(matchSettlementFile)
                .next(findMissingInFile)
                .build();
    }

    @Bean
    public Step clearPreviousResults(JobRepository jobRepository, PlatformTransactionManager tx,
                                     ReconResultRepository results) {
        Tasklet clear = (contribution, chunkContext) -> {
            LocalDate runDate = runDate(chunkContext.getStepContext().getJobParameters().get(RUN_DATE));
            int removed = results.deleteByRunDate(runDate);
            if (removed > 0) {
                log.info("Removed {} earlier reconciliation results for {}", removed, runDate);
            }
            return RepeatStatus.FINISHED;
        };
        return new StepBuilder("clearPreviousResults", jobRepository).tasklet(clear, tx).build();
    }

    @Bean
    public Step matchSettlementFile(JobRepository jobRepository, PlatformTransactionManager tx,
                                    FlatFileItemReader<SettlementLine> settlementReader,
                                    ItemProcessor<SettlementLine, ReconResult> reconProcessor,
                                    ItemWriter<ReconResult> reconWriter) {
        return new StepBuilder("matchSettlementFile", jobRepository)
                .<SettlementLine, ReconResult>chunk(CHUNK_SIZE, tx)
                .reader(settlementReader)
                .processor(reconProcessor)
                .writer(reconWriter)
                .faultTolerant()
                .skip(FlatFileParseException.class)
                .skipLimit(SKIP_LIMIT)
                .build();
    }

    /** Step-scoped so each run reads the file for its own run date. A missing file fails the run. */
    @Bean
    @StepScope
    public FlatFileItemReader<SettlementLine> settlementReader(
            @Value("#{jobParameters['runDate']}") LocalDate runDate,
            @Value("${app.recon.input-dir}") String inputDir) {
        return new FlatFileItemReaderBuilder<SettlementLine>()
                .name("settlementReader")
                .resource(new FileSystemResource(Path.of(inputDir, "settlement-" + runDate + ".csv")))
                .linesToSkip(1)
                .delimited()
                .names("reference", "amount", "currency", "status")
                .fieldSetMapper(fs -> new SettlementLine(
                        fs.readString("reference").trim(),
                        fs.readBigDecimal("amount"),
                        fs.readString("currency").trim().toUpperCase(),
                        fs.readString("status").trim().toUpperCase()))
                .build();
    }

    @Bean
    @StepScope
    public ItemProcessor<SettlementLine, ReconResult> reconProcessor(
            @Value("#{jobParameters['runDate']}") LocalDate runDate,
            PaymentRepository payments,
            ReconciliationMatcher matcher) {
        return line -> matcher.match(runDate, line, payments.findByReference(line.reference()));
    }

    @Bean
    public ItemWriter<ReconResult> reconWriter(ReconResultRepository results) {
        return chunk -> results.saveAll(chunk.getItems());
    }

    @Bean
    public Step findMissingInFile(JobRepository jobRepository, PlatformTransactionManager tx,
                                  PaymentRepository payments, ReconResultRepository results) {
        Tasklet findMissing = (contribution, chunkContext) -> {
            LocalDate runDate = runDate(chunkContext.getStepContext().getJobParameters().get(RUN_DATE));
            Instant from = runDate.atStartOfDay(ZoneOffset.UTC).toInstant();
            Instant to = from.plus(1, ChronoUnit.DAYS);

            List<Payment> settled = payments.findByStatusAndUpdatedAtGreaterThanEqualAndUpdatedAtLessThan(
                    PaymentStatus.SETTLED, from, to);
            int missing = 0;
            for (Payment p : settled) {
                if (!results.existsByRunDateAndReference(runDate, p.getReference())) {
                    results.save(ReconResult.missingInFile(runDate, p));
                    missing++;
                }
            }
            contribution.incrementWriteCount(missing);

            StringBuilder summary = new StringBuilder();
            for (ReconResult.Type type : ReconResult.Type.values()) {
                summary.append(type).append('=').append(results.countByRunDateAndType(runDate, type)).append(' ');
            }
            log.info("Reconciliation {} finished: {}", runDate, summary.toString().trim());
            return RepeatStatus.FINISHED;
        };
        return new StepBuilder("findMissingInFile", jobRepository).tasklet(findMissing, tx).build();
    }

    static LocalDate runDate(Object value) {
        if (value instanceof LocalDate date) {
            return date;
        }
        return LocalDate.parse(String.valueOf(value));
    }
}
