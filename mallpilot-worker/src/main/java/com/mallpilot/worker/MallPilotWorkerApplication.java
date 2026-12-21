package com.mallpilot.worker;

import com.mallpilot.common.queue.QueueModuleConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Standalone outbox worker: the same OutboxProcessor the api can run in-process, started on its own so it
 * can be deployed, restarted and scaled without touching the api. Run several copies if you like:
 * FOR UPDATE SKIP LOCKED keeps them from taking the same events.
 *
 * <p>When this runs, start the api with {@code mallpilot.worker.in-process=false}.
 */
@SpringBootApplication
@Import(QueueModuleConfig.class)
@EnableScheduling
public class MallPilotWorkerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MallPilotWorkerApplication.class, args);
    }
}
