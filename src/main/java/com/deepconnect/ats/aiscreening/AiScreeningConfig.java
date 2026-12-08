package com.deepconnect.ats.aiscreening;

import java.util.concurrent.Executor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableAsync
public class AiScreeningConfig {

    // A single worker keeps requests sequential so the local GPU is never asked to run several 14B inferences at once
    @Bean(name = "aiScreeningExecutor")
    public Executor aiScreeningExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("ai-screening-");
        return executor;
    }
}
