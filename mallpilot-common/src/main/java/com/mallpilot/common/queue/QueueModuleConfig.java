package com.mallpilot.common.queue;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Everything api and worker share for queue reports. Each app imports this one class
 * ({@code @Import(QueueModuleConfig.class)}) instead of scanning the whole common package.
 */
@Configuration
@ComponentScan(basePackageClasses = QueueModuleConfig.class)
@MapperScan("com.mallpilot.common.mapper")
@EnableConfigurationProperties(QueueProperties.class)
public class QueueModuleConfig {

    /** Injected everywhere we need "now", so tests can pin the time (e.g. pretend it is January). */
    @Bean
    @ConditionalOnMissingBean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
