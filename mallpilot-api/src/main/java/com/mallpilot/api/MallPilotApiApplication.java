package com.mallpilot.api;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.mallpilot.common.mapper")
public class MallPilotApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(MallPilotApiApplication.class, args);
    }
}
