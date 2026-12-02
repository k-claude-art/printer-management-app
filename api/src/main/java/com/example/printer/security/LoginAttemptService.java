package com.example.printer.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * パスワードの総当たり（何度も試して当てる攻撃）を防ぐ。
 * 接続元（IP アドレス）ごとに失敗回数を数え、続けて maxFailures 回間違えたら lockDuration の間ログインできなくする。
 * 最後の失敗から lockDuration たつと、失敗回数は 0 に戻る。
 */
@Component
public class LoginAttemptService {

    /** 記録が増えすぎたら、期限切れのものを捨てる（メモリを使い切られないように） */
    private static final int CLEANUP_THRESHOLD = 10_000;

    private record Attempts(int failures, Instant lastFailure, Instant lockedUntil) {}

    private final Clock clock;
    private final int maxFailures;
    private final Duration lockDuration;
    private final Map<String, Attempts> byClient = new ConcurrentHashMap<>();

    @Autowired
    public LoginAttemptService(@Value("${printer.auth.max-failures:5}") int maxFailures,
                               @Value("${printer.auth.lock-minutes:5}") int lockMinutes) {
        this(Clock.systemUTC(), maxFailures, Duration.ofMinutes(lockMinutes));
    }

    LoginAttemptService(Clock clock, int maxFailures, Duration lockDuration) {
        this.clock = clock;
        this.maxFailures = maxFailures;
        this.lockDuration = lockDuration;
    }

    /** ロック中なら、解除までの残り時間 */
    public Optional<Duration> lockedFor(String client) {
        Attempts a = byClient.get(client);
        Instant now = clock.instant();
        if (a == null || a.lockedUntil() == null || !now.isBefore(a.lockedUntil())) {
            return Optional.empty();
        }
        return Optional.of(Duration.between(now, a.lockedUntil()));
    }

    public void recordFailure(String client) {
        Instant now = clock.instant();
        byClient.compute(client, (k, a) -> {
            int failures = (a == null || isExpired(a, now)) ? 1 : a.failures() + 1;
            Instant lockedUntil = failures >= maxFailures ? now.plus(lockDuration) : null;
            return new Attempts(failures, now, lockedUntil);
        });
        if (byClient.size() > CLEANUP_THRESHOLD) {
            byClient.values().removeIf(a -> isExpired(a, now));
        }
    }

    public void recordSuccess(String client) {
        byClient.remove(client);
    }

    /** ロック中ではなく、最後の失敗から lockDuration 以上たっている */
    private boolean isExpired(Attempts a, Instant now) {
        boolean locked = a.lockedUntil() != null && now.isBefore(a.lockedUntil());
        return !locked && !now.isBefore(a.lastFailure().plus(lockDuration));
    }
}
