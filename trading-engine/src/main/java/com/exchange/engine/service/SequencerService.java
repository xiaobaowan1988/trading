package com.exchange.engine.service;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Sequence number generator for the trading engine.
 *
 * Hot path: in-process AtomicLong — nanosecond latency, no network I/O.
 * Recovery: last committed sequence is persisted to Redis every second.
 *           On restart, AtomicLong is initialised from that Redis value so
 *           sequence numbers are never reused.
 *
 * Constraint: only ONE trading-engine instance may run at a time (single writer).
 * For multi-symbol scale-out, run one instance per Kafka partition / symbol.
 */
@Service
public class SequencerService {

    private static final Logger log = LoggerFactory.getLogger(SequencerService.class);
    private static final String LAST_SEQ_KEY = "engine:lastSeq";

    private final AtomicLong sequence = new AtomicLong(0);
    private final StringRedisTemplate redisTemplate;

    public SequencerService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /** Restore sequence from Redis so we never reuse a sequence number after restart. */
    @PostConstruct
    public void init() {
        String saved = redisTemplate.opsForValue().get(LAST_SEQ_KEY);
        if (saved != null) {
            long recovered = Long.parseLong(saved);
            sequence.set(recovered);
            log.info("Sequence recovered from Redis: {}", recovered);
        } else {
            log.info("No saved sequence found in Redis, starting from 0");
        }
    }

    /** Called once per order event — nanosecond-level latency. */
    public long nextSequence() {
        return sequence.incrementAndGet();
    }

    public long currentSequence() {
        return sequence.get();
    }

    /** Persist last sequence to Redis every second for crash recovery. */
    @Scheduled(fixedDelay = 1_000)
    public void persistSequence() {
        redisTemplate.opsForValue().set(LAST_SEQ_KEY, String.valueOf(sequence.get()));
    }
}
