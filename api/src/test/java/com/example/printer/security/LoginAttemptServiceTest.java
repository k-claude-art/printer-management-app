package com.example.printer.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;

/** パスワードの総当たりを防ぐため、続けて間違えたら一定時間ログインできなくする */
class LoginAttemptServiceTest {

    private MutableClock clock;
    private LoginAttemptService attempts;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-02T09:00:00Z"));
        attempts = new LoginAttemptService(clock, 5, Duration.ofMinutes(5));
    }

    @Test
    @DisplayName("4回までの失敗ではロックしない")
    void notLockedBelowLimit() {
        for (int i = 0; i < 4; i++) attempts.recordFailure("10.0.0.1");
        assertThat(attempts.lockedFor("10.0.0.1")).isEmpty();
    }

    @Test
    @DisplayName("5回続けて失敗するとロックし、残り時間を返す")
    void lockedAtLimit() {
        for (int i = 0; i < 5; i++) attempts.recordFailure("10.0.0.1");
        assertThat(attempts.lockedFor("10.0.0.1")).contains(Duration.ofMinutes(5));

        clock.advance(Duration.ofMinutes(2));
        assertThat(attempts.lockedFor("10.0.0.1")).contains(Duration.ofMinutes(3));
    }

    @Test
    @DisplayName("ロックは時間がたつと解除され、失敗回数も0に戻る")
    void unlocksAfterDuration() {
        for (int i = 0; i < 5; i++) attempts.recordFailure("10.0.0.1");
        clock.advance(Duration.ofMinutes(5));
        assertThat(attempts.lockedFor("10.0.0.1")).isEmpty();

        attempts.recordFailure("10.0.0.1"); // 解除後の1回目ではまたロックしない
        assertThat(attempts.lockedFor("10.0.0.1")).isEmpty();
    }

    @Test
    @DisplayName("ロックは接続元ごと。ほかの人には影響しない")
    void perClient() {
        for (int i = 0; i < 5; i++) attempts.recordFailure("10.0.0.1");
        assertThat(attempts.lockedFor("10.0.0.2")).isEmpty();
    }

    @Test
    @DisplayName("ログインに成功すると失敗回数をリセットする")
    void successResets() {
        for (int i = 0; i < 4; i++) attempts.recordFailure("10.0.0.1");
        attempts.recordSuccess("10.0.0.1");
        attempts.recordFailure("10.0.0.1");
        assertThat(attempts.lockedFor("10.0.0.1")).isEmpty();
    }

    @Test
    @DisplayName("しばらく失敗がなければ、古い失敗回数は数えない")
    void oldFailuresExpire() {
        for (int i = 0; i < 4; i++) attempts.recordFailure("10.0.0.1");
        clock.advance(Duration.ofMinutes(6));
        attempts.recordFailure("10.0.0.1");
        assertThat(attempts.lockedFor("10.0.0.1")).isEmpty();
    }

    /** テスト用に進められる時計 */
    static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }
}
