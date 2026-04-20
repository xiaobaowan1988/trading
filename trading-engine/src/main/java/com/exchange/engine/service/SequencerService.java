package com.exchange.engine.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class SequencerService {

    private static final Logger log = LoggerFactory.getLogger(SequencerService.class);
    private static final String SEQ_KEY = "trading:sequence";

    private final StringRedisTemplate redisTemplate;

    public SequencerService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public long nextSequence() {
        Long seq = redisTemplate.opsForValue().increment(SEQ_KEY);
        if (seq == null) {
            throw new IllegalStateException("Redis returned null for sequence increment");
        }
        return seq;
    }

    public long currentSequence() {
        String val = redisTemplate.opsForValue().get(SEQ_KEY);
        return val == null ? 0L : Long.parseLong(val);
    }
}
