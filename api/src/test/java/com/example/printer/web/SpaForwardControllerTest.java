package com.example.printer.web;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 画面の URL を直接開いたり再読み込みしたりしても、Angular の画面（index.html）が返ることを確認する */
class SpaForwardControllerTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new SpaForwardController()).build();
    }

    @Test
    @DisplayName("Angular の画面の URL は index.html に転送する")
    void forwardsScreens() throws Exception {
        for (String url : new String[] {"/printers/p3", "/jobs", "/errors"}) {
            mvc.perform(get(url)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        }
    }

    @Test
    @DisplayName("画面ではない URL は転送しない")
    void doesNotForwardOthers() throws Exception {
        mvc.perform(get("/printers/p3/extra")).andExpect(status().isNotFound());
        mvc.perform(get("/unknown")).andExpect(status().isNotFound());
    }
}
