package com.mallpilot.api.config;

import com.mallpilot.common.queue.QueueModuleConfig;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Pulls in the shared queue code (mappers, Redis summaries, outbox processor) and turns on @Scheduled.
 *
 * <p>Kept out of the main class on purpose: web-layer tests ({@code @WebMvcTest}) skip @Configuration
 * classes, so they start without MySQL or Redis.
 */
@Configuration
@Import(QueueModuleConfig.class)
@EnableScheduling
public class QueueConfig {
}
