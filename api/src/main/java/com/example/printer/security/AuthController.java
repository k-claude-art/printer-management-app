package com.example.printer.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * ログイン API。ログアウト（POST /api/auth/logout）は SecurityConfig の logout が処理する。
 * 成功：204。失敗：401（何が違うかは返さない）。続けて失敗してロック中：429 と Retry-After（秒）。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    /** BCrypt が扱えるのは 72 バイトまで。それより長い入力は照合せずに失敗にする */
    private static final int MAX_PASSWORD_BYTES = 72;

    public record LoginRequest(String password) {}

    private final AuthenticationManager authenticationManager;
    private final SessionAuthenticationStrategy sessionStrategy;
    private final SecurityContextRepository contextRepository;
    private final LoginAttemptService attempts;
    private final CsrfTokenRepository csrfRepository;
    /** 公開デモ用のパスワードの案内（printer.auth.demo-hint）。空なら案内を出さない */
    private final String demoHint;

    public AuthController(AuthenticationManager authenticationManager, SessionAuthenticationStrategy sessionStrategy,
                          SecurityContextRepository contextRepository, LoginAttemptService attempts,
                          CsrfTokenRepository csrfRepository,
                          @Value("${printer.auth.demo-hint:}") String demoHint) {
        this.authenticationManager = authenticationManager;
        this.sessionStrategy = sessionStrategy;
        this.contextRepository = contextRepository;
        this.attempts = attempts;
        this.csrfRepository = csrfRepository;
        this.demoHint = demoHint == null ? "" : demoHint.strip();
    }

    /**
     * 公開デモ用のパスワードの案内。ログインしていなくても取得できる。
     * 画面（JavaScript）にパスワードを書かないため、案内はサーバーの設定から渡す。設定が空なら 204。
     */
    @GetMapping("/demo-hint")
    public ResponseEntity<Map<String, String>> demoHint() {
        if (demoHint.isEmpty()) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok(Map.of("hint", demoHint));
    }

    @PostMapping("/login")
    public ResponseEntity<Void> login(@RequestBody(required = false) LoginRequest body,
                                      HttpServletRequest request, HttpServletResponse response) {
        String client = request.getRemoteAddr();
        Optional<Duration> locked = attempts.lockedFor(client);
        if (locked.isPresent()) {
            long seconds = Math.max(1, (locked.get().toMillis() + 999) / 1000);
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                    .build();
        }

        String password = body == null ? null : body.password();
        if (password == null || password.isEmpty()
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            return fail(client);
        }
        try {
            Authentication auth = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(SecurityConfig.USERNAME, password));
            sessionStrategy.onAuthentication(auth, request, response);
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(auth);
            SecurityContextHolder.setContext(context);
            contextRepository.saveContext(context, request, response);
            // CSRF トークンも作り直し、この応答の Cookie で渡す（ログイン前のトークンは使えなくする）
            csrfRepository.saveToken(csrfRepository.generateToken(request), request, response);
            attempts.recordSuccess(client);
            log.info("ログインしました（接続元 {}）", client);
            return ResponseEntity.noContent().build();
        } catch (AuthenticationException e) {
            return fail(client);
        }
    }

    /** ログインしているかの確認。ログインしていなければ SecurityConfig により 401 になる */
    @GetMapping("/me")
    public Map<String, Boolean> me() {
        return Map.of("authenticated", true);
    }

    private ResponseEntity<Void> fail(String client) {
        attempts.recordFailure(client);
        log.warn("ログインに失敗しました（接続元 {}）", client);
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
}
