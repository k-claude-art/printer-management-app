package com.example.printer.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ログイン（認証）を、Spring Security を含めた実際の設定で確認する。
 * パスワードはサーバーだけが知っていて（ハッシュで保存）、画面には持たせない。
 * CSRF トークンは、ブラウザ（Angular）と同じく XSRF-TOKEN Cookie から取り出して X-XSRF-TOKEN ヘッダーで送る。
 */
@SpringBootTest(properties = AuthSecurityTest.PASSWORD_HASH_PROPERTY)
@AutoConfigureMockMvc
class AuthSecurityTest {

    /** テスト専用のパスワード。本番のパスワードはテストに書かない */
    static final String PASSWORD = "test-password";
    /** PASSWORD の BCrypt ハッシュ（テストを速くするため強度は最小の 4） */
    static final String PASSWORD_HASH_PROPERTY =
            "printer.auth.password-hash=$2a$04$J2csxeT6.cnvwo6k7BmKoeBujxcb1UJ5eGh.xFNd4zVMfWxEnKZMu";

    /** テストごとに接続元 IP を変えて、ロックの影響を受けないようにする */
    private static final AtomicInteger IP = new AtomicInteger(1);

    @Autowired
    private MockMvc mvc;

    /** ログイン後の状態：セッションと、作り直された CSRF トークン */
    private record Session(MockHttpSession session, Cookie xsrf) {}

    private static String newIp() {
        return "10.1.0." + IP.getAndIncrement();
    }

    /** 画面を開いたときと同じく、最初の GET で CSRF トークンの Cookie を受け取る */
    private Cookie xsrfCookie() throws Exception {
        Cookie c = mvc.perform(get("/api/auth/me")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(c).isNotNull();
        return c;
    }

    private static MockHttpServletRequestBuilder withXsrf(MockHttpServletRequestBuilder req, Cookie xsrf) {
        return req.cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue());
    }

    private MockHttpServletRequestBuilder login(String password, String ip) throws Exception {
        return withXsrf(post("/api/auth/login"), xsrfCookie())
                .with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"" + password + "\"}");
    }

    private Session loggedIn() throws Exception {
        MvcResult res = mvc.perform(login(PASSWORD, newIp())).andExpect(status().isNoContent()).andReturn();
        return new Session((MockHttpSession) res.getRequest().getSession(false),
                res.getResponse().getCookie("XSRF-TOKEN"));
    }

    @Test
    @DisplayName("ログインしていないと API は 401（データを返さない）")
    void apiRequiresLogin() throws Exception {
        mvc.perform(get("/api/summary")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/printers")).andExpect(status().isUnauthorized());
        mvc.perform(withXsrf(post("/api/simulation/stop"), xsrfCookie())).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("画面（HTML）はログイン前でも返す。ログイン画面は Angular が出す")
    void screensArePublic() throws Exception {
        mvc.perform(get("/jobs")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
    }

    @Test
    @DisplayName("GET /api/auth/me：ログイン前は 401。CSRF 対策のトークンを Cookie で渡す")
    void meBeforeLogin() throws Exception {
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andExpect(cookie().httpOnly("XSRF-TOKEN", false)); // Angular が読んでヘッダーに入れる
    }

    @Test
    @DisplayName("正しいパスワードでログインすると 204。同じセッションで API を使える")
    void loginSuccess() throws Exception {
        Session s = loggedIn();
        mvc.perform(get("/api/summary").session(s.session())).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(s.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true));
        mvc.perform(withXsrf(post("/api/simulation/start"), s.xsrf()).session(s.session()))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("ログインするとセッション ID と CSRF トークンを作り直す（セッション固定攻撃の対策）")
    void loginRenewsSessionAndToken() throws Exception {
        MockHttpSession before = new MockHttpSession();
        String oldId = before.getId();
        Cookie oldXsrf = xsrfCookie();
        MvcResult res = mvc.perform(withXsrf(post("/api/auth/login"), oldXsrf)
                        .session(before)
                        // 実際のサーバーと同じく「Cookie で届いた有効なセッション」として扱う
                        .with(r -> { r.setRequestedSessionIdValid(true); r.setRemoteAddr(newIp()); return r; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isNoContent()).andReturn();
        assertThat(res.getRequest().getSession(false).getId()).isNotEqualTo(oldId);
        Cookie newXsrf = res.getResponse().getCookie("XSRF-TOKEN");
        assertThat(newXsrf).isNotNull();
        assertThat(newXsrf.getValue()).isNotEmpty().isNotEqualTo(oldXsrf.getValue());
    }

    @Test
    @DisplayName("パスワードが違うと 401。ログイン状態にはならない")
    void wrongPassword() throws Exception {
        MvcResult res = mvc.perform(login("124", newIp())).andExpect(status().isUnauthorized()).andReturn();
        MockHttpSession session = (MockHttpSession) res.getRequest().getSession(false);
        var req = get("/api/summary");
        if (session != null) req.session(session);
        mvc.perform(req).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("空・長すぎるパスワード・パスワードなしも 401（500 にしない）")
    void badInput() throws Exception {
        mvc.perform(login("", newIp())).andExpect(status().isUnauthorized());
        mvc.perform(login("a".repeat(200), newIp())).andExpect(status().isUnauthorized());
        mvc.perform(withXsrf(post("/api/auth/login"), xsrfCookie())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("CSRF トークンのない・違う POST は 403（ほかのサイトから勝手に送らせない）")
    void csrfRequired() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isForbidden());
        Session s = loggedIn();
        mvc.perform(post("/api/simulation/stop").session(s.session())).andExpect(status().isForbidden());
        mvc.perform(post("/api/simulation/stop").session(s.session())
                        .cookie(s.xsrf()).header("X-XSRF-TOKEN", "forged"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("5回続けて間違えるとロック（429）。ロック中は正しいパスワードでも入れない")
    void lockout() throws Exception {
        String ip = newIp();
        for (int i = 0; i < 5; i++) {
            mvc.perform(login("wrong", ip)).andExpect(status().isUnauthorized());
        }
        mvc.perform(login(PASSWORD, ip))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "300"));
        mvc.perform(login(PASSWORD, newIp())).andExpect(status().isNoContent()); // 別の接続元は影響なし
    }

    @Test
    @DisplayName("ログアウトするとセッションが無効になり、API は 401 に戻る")
    void logout() throws Exception {
        Session s = loggedIn();
        mvc.perform(withXsrf(post("/api/auth/logout"), s.xsrf()).session(s.session()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/summary").session(s.session())).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("セキュリティ用のヘッダーを付ける")
    void securityHeaders() throws Exception {
        mvc.perform(get("/api/auth/me"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "same-origin"))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'self'")));
    }
}
