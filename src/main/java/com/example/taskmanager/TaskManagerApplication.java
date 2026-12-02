package com.example.taskmanager;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class TaskManagerApplication {

    public static void main(String[] args) {
        SpringApplication.run(TaskManagerApplication.class, args);
    }

    @Bean
    CommandLineRunner checkSecurityBeans(ApplicationContext ctx) {
        return args -> {
            System.out.println("SecurityConfig present? " + ctx.containsBean("securityConfig"));
            System.out.println("ReactiveUserDetailsService beans: " +
                    java.util.Arrays.toString(ctx.getBeanNamesForType(
                            org.springframework.security.core.userdetails.ReactiveUserDetailsService.class)));
            System.out.println("SecurityWebFilterChain beans: " +
                    java.util.Arrays.toString(ctx.getBeanNamesForType(
                            org.springframework.security.web.server.SecurityWebFilterChain.class)));
        };
    }
}