package com.mallpilot.worker;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Outbox worker. Weeks 1-2 the polling loop runs inside mallpilot-api (@Scheduled);
 * in week 3 the same code moves here so it can be deployed and scaled on its own.
 */
@SpringBootApplication
@MapperScan("com.mallpilot.common.mapper")
public class MallPilotWorkerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MallPilotWorkerApplication.class, args);
    }
}
