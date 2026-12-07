package com.example.printer.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 公開デモ用のパスワードの案内（GET /api/auth/demo-hint）。
 * 画面にはパスワードを書かず、サーバーの設定（printer.auth.demo-hint）から渡す。設定を空にすれば案内は出ない。
 */
class DemoHintTest {

    @Nested
    @SpringBootTest(properties = "printer.auth.demo-hint=demo-hint-for-test")
    @AutoConfigureMockMvc
    @DisplayName("案内を設定しているとき")
    class Configured {
        @Autowired
        private MockMvc mvc;

        @Test
        @DisplayName("ログインしていなくても、設定した案内を返す")
        void returnsHintWithoutLogin() throws Exception {
            mvc.perform(get("/api/auth/demo-hint"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hint").value("demo-hint-for-test"));
        }
    }

    @Nested
    @SpringBootTest(properties = "printer.auth.demo-hint=")
    @AutoConfigureMockMvc
    @DisplayName("案内が空のとき")
    class Empty {
        @Autowired
        private MockMvc mvc;

        @Test
        @DisplayName("204 で何も返さない（画面に案内を出さない）")
        void returnsNoContent() throws Exception {
            mvc.perform(get("/api/auth/demo-hint"))
                    .andExpect(status().isNoContent())
                    .andExpect(content().string(""));
        }
    }
}
