package com.exchange.push.websocket;

import com.exchange.common.util.JsonUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
public class MarketWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(MarketWebSocketHandler.class);

    // sessionId -> session
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    // Market broadcast: all sessions subscribed to trades
    private final List<WebSocketSession> tradeSubscribers = new CopyOnWriteArrayList<>();

    // User-specific: userId -> sessions
    private final Map<Long, List<WebSocketSession>> userSubscribers = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.put(session.getId(), session);
        // Subscribe to market data by default
        tradeSubscribers.add(session);

        // Extract userId from query param if provided
        String query = session.getUri() != null ? session.getUri().getQuery() : null;
        if (query != null) {
            for (String param : query.split("&")) {
                String[] kv = param.split("=");
                if (kv.length == 2 && "userId".equals(kv[0])) {
                    try {
                        Long userId = Long.parseLong(kv[1]);
                        userSubscribers.computeIfAbsent(userId, k -> new CopyOnWriteArrayList<>())
                                .add(session);
                        session.getAttributes().put("userId", userId);
                        log.info("Session {} subscribed for userId={}", session.getId(), userId);
                    } catch (NumberFormatException ignored) {}
                }
            }
        }
        log.info("WebSocket connected: sessionId={}, total={}", session.getId(), sessions.size());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session.getId());
        tradeSubscribers.remove(session);

        Long userId = (Long) session.getAttributes().get("userId");
        if (userId != null) {
            List<WebSocketSession> userSessions = userSubscribers.get(userId);
            if (userSessions != null) {
                userSessions.remove(session);
                if (userSessions.isEmpty()) {
                    userSubscribers.remove(userId);
                }
            }
        }
        log.info("WebSocket closed: sessionId={}, status={}", session.getId(), status);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        try {
            Map<?, ?> msg = JsonUtil.fromJson(message.getPayload(), Map.class);
            String action = String.valueOf(msg.get("action"));

            if ("ping".equals(action)) {
                sendToSession(session, Map.of("type", "pong", "timestamp", System.currentTimeMillis()));
            }
        } catch (Exception e) {
            log.debug("Failed to process message: {}", message.getPayload());
        }
    }

    /** Broadcast a trade event to all market subscribers. */
    public void broadcastTrade(Object event) {
        Map<String, Object> msg = Map.of("type", "trade", "data", event);
        String json = JsonUtil.toJson(msg);
        broadcast(tradeSubscribers, json);
    }

    /** Push an order update to a specific user's sessions. */
    public void pushOrderUpdate(Long userId, Object event) {
        List<WebSocketSession> userSessions = userSubscribers.get(userId);
        if (userSessions == null || userSessions.isEmpty()) return;

        Map<String, Object> msg = Map.of("type", "orderUpdate", "data", event);
        String json = JsonUtil.toJson(msg);
        broadcast(userSessions, json);
    }

    private void broadcast(List<WebSocketSession> targets, String json) {
        TextMessage textMessage = new TextMessage(json);
        List<WebSocketSession> stale = new ArrayList<>();

        for (WebSocketSession session : targets) {
            if (!session.isOpen()) {
                stale.add(session);
                continue;
            }
            sendToSession(session, textMessage);
        }

        // Remove stale sessions
        if (!stale.isEmpty()) {
            targets.removeAll(stale);
            stale.forEach(s -> sessions.remove(s.getId()));
        }
    }

    private void sendToSession(WebSocketSession session, Object payload) {
        try {
            if (!session.isOpen()) return;
            String json = payload instanceof TextMessage
                    ? ((TextMessage) payload).getPayload()
                    : JsonUtil.toJson(payload);
            synchronized (session) {
                session.sendMessage(new TextMessage(json));
            }
        } catch (IOException e) {
            log.debug("Failed to send to session {}: {}", session.getId(), e.getMessage());
        }
    }

    private void sendToSession(WebSocketSession session, TextMessage message) {
        try {
            if (!session.isOpen()) return;
            synchronized (session) {
                session.sendMessage(message);
            }
        } catch (IOException e) {
            log.debug("Failed to send to session {}: {}", session.getId(), e.getMessage());
        }
    }

    /** Periodic cleanup of stale sessions. */
    @Scheduled(fixedDelay = 30_000)
    public void cleanupStaleSessions() {
        sessions.entrySet().removeIf(e -> !e.getValue().isOpen());
        tradeSubscribers.removeIf(s -> !s.isOpen());
        userSubscribers.values().forEach(list -> list.removeIf(s -> !s.isOpen()));
        log.debug("Active WebSocket sessions: {}", sessions.size());
    }

    public int getSessionCount() {
        return sessions.size();
    }
}
