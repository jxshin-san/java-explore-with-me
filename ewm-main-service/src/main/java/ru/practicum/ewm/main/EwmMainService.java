package ru.practicum.ewm.main;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = {
        "ru.practicum.ewm.config",
        "ru.practicum.ewm.controller",
        "ru.practicum.ewm.exception",
        "ru.practicum.ewm.service"
})
@EntityScan("ru.practicum.ewm.model")
@EnableJpaRepositories("ru.practicum.ewm.repository")
public class EwmMainService {
    public static void main(String[] args) {
        SpringApplication.run(EwmMainService.class, args);
    }
}
