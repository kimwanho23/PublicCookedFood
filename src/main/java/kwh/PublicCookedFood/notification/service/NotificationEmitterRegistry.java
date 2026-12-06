package kwh.PublicCookedFood.notification.service;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

final class NotificationEmitterRegistry {

    private final Map<Long, EmitterBucket> emittersByReceiver = new ConcurrentHashMap<>();
    private final AtomicLong emitterSequence = new AtomicLong();

    /**
     * 등록과 마지막 연결 제거(remove)를 같은 키의 compute 안에서 처리해 직렬화한다.
     * 재연결이 이전 연결 정리와 겹쳐도 새 연결이 들어간 버킷이 맵에서 제거되지 않는다.
     */
    EmitterSession register(Long receiverId, long timeoutMs) {
        long sequence = emitterSequence.incrementAndGet();
        EmitterSession[] registered = new EmitterSession[1];
        emittersByReceiver.compute(receiverId, (id, bucket) -> {
            EmitterBucket target = bucket == null ? new EmitterBucket(id) : bucket;
            registered[0] = target.register(sequence, timeoutMs);
            return target;
        });
        return registered[0];
    }

    List<EmitterSession> sessionsForReceiver(Long receiverId) {
        EmitterBucket emitterBucket = emittersByReceiver.get(receiverId);
        if (emitterBucket == null) {
            return List.of();
        }
        return emitterBucket.sessions();
    }

    List<EmitterSession> allSessions() {
        List<EmitterSession> sessions = new ArrayList<>(activeEmitterCount());
        emittersByReceiver.values().forEach(emitterBucket -> emitterBucket.appendSessionsTo(sessions));
        return sessions;
    }

    List<SseEmitter> clear(Long receiverId) {
        EmitterBucket emitterBucket = emittersByReceiver.remove(receiverId);
        if (emitterBucket == null) {
            return List.of();
        }
        return emitterBucket.clear();
    }

    void remove(Long receiverId, String emitterId) {
        emittersByReceiver.computeIfPresent(receiverId, (id, bucket) -> {
            bucket.remove(emitterId);
            return bucket.isEmpty() ? null : bucket;
        });
    }

    boolean isEmpty() {
        return emittersByReceiver.isEmpty();
    }

    int receiverCount() {
        return emittersByReceiver.size();
    }

    int activeEmitterCount() {
        return emittersByReceiver.values().stream()
                .mapToInt(EmitterBucket::size)
                .sum();
    }

    record EmitterSession(Long receiverId, String emitterId, SseEmitter emitter) {
    }

    private static final class EmitterBucket {

        private final Long receiverId;
        private final Map<String, SseEmitter> emitters = new ConcurrentHashMap<>();

        private EmitterBucket(Long receiverId) {
            this.receiverId = receiverId;
        }

        private EmitterSession register(long sequence, long timeoutMs) {
            String emitterId = receiverId + "_" + sequence;
            SseEmitter emitter = new SseEmitter(timeoutMs);
            emitters.put(emitterId, emitter);
            return new EmitterSession(receiverId, emitterId, emitter);
        }

        private List<EmitterSession> sessions() {
            List<EmitterSession> sessions = new ArrayList<>(emitters.size());
            appendSessionsTo(sessions);
            return sessions;
        }

        private void appendSessionsTo(List<EmitterSession> sessions) {
            emitters.forEach((emitterId, emitter) -> sessions.add(new EmitterSession(receiverId, emitterId, emitter)));
        }

        private List<SseEmitter> clear() {
            List<SseEmitter> removedEmitters = new ArrayList<>(emitters.values());
            emitters.clear();
            return removedEmitters;
        }

        private void remove(String emitterId) {
            emitters.remove(emitterId);
        }

        private boolean isEmpty() {
            return emitters.isEmpty();
        }

        private int size() {
            return emitters.size();
        }
    }
}
