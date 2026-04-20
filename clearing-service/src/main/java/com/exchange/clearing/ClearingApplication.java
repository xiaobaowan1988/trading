package com.exchange.clearing;

import com.exchange.clearing.service.ClearingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@SpringBootApplication
@EnableAsync
public class ClearingApplication {

    private static final Logger log = LoggerFactory.getLogger(ClearingApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(ClearingApplication.class, args);
    }

    /**
     * On startup: load all MySQL balances into Redis before accepting requests.
     * This ensures order-api can call Redis Lua immediately without HTTP warm-up.
     */
    @Bean
    public ApplicationRunner balanceSyncRunner(ClearingService clearingService) {
        return args -> {
            log.info("Syncing balances from MySQL to Redis...");
            clearingService.syncBalancesToRedis();
            log.info("Balance sync complete. Service ready.");
        };
    }

    /**
     * Dedicated thread pool for async MySQL audit writes.
     * Keeps audit persistence off the Kafka/Redis hot path.
     */
    @Bean(name = "auditExecutor")
    public Executor auditExecutor() {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setCorePoolSize(4);
        ex.setMaxPoolSize(8);
        ex.setQueueCapacity(10_000);
        ex.setThreadNamePrefix("audit-");
        ex.initialize();
        return ex;
    }
}
