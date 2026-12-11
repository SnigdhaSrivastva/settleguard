package com.snigdha.payments.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables the outbox relay poll and the nightly reconciliation schedule. */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
