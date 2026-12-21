package com.mallpilot.api.config;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the MyBatis-Plus mappers from mallpilot-common.
 *
 * <p>Kept off the main class on purpose: web-layer tests ({@code @WebMvcTest}) skip @Configuration
 * classes, so they can start without a database.
 */
@Configuration
@MapperScan("com.mallpilot.common.mapper")
public class MyBatisConfig {
}
