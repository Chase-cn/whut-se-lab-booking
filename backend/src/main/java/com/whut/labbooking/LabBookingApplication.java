package com.whut.labbooking;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 实验室共享设备预约与审核系统 —— 启动类。
 */
@SpringBootApplication
@MapperScan("com.whut.labbooking.mapper")
@EnableScheduling
public class LabBookingApplication {

    public static void main(String[] args) {
        SpringApplication.run(LabBookingApplication.class, args);
    }
}
