package com.example.printer.web;

import com.example.printer.service.PrinterQueryService;
import com.example.printer.service.PrinterSimulator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** API の入口（URL・パラメーター・ステータスコード・JSON の形）を確認する */
class PrinterControllerTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        PrinterSimulator sim = new PrinterSimulator(() -> 0.5);
        mvc = MockMvcBuilders.standaloneSetup(new PrinterController(sim, new PrinterQueryService(sim))).build();
    }

    @Test
    @DisplayName("GET /api/summary は集計だけを返す")
    void summary() throws Exception {
        mvc.perform(get("/api/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPrinters").value(8))
                .andExpect(jsonPath("$.unresolvedErrors").value(5))
                .andExpect(jsonPath("$.running").value(true))
                .andExpect(jsonPath("$.printers").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/printers は一覧用の項目を返す。状態は小文字の文字列")
    void printers() throws Exception {
        mvc.perform(get("/api/printers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(8)))
                .andExpect(jsonPath("$[0].status").value("printing"))
                .andExpect(jsonPath("$[0].currentJob.document").value("月次報告書_11月.pdf"))
                .andExpect(jsonPath("$[0].waitingJobs").value(2))
                .andExpect(jsonPath("$[0].ip").doesNotExist()); // 一覧には詳細用の項目を含めない
    }

    @Test
    @DisplayName("GET /api/printers?status=&q= で絞り込み・検索")
    void printersFilter() throws Exception {
        mvc.perform(get("/api/printers").param("status", "paper_out"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value("p5"));
        mvc.perform(get("/api/printers").param("q", "物流"))
                .andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/printers").param("status", "broken"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /api/printers/{id} は詳細を返す。ない ID は 404")
    void printerDetail() throws Exception {
        mvc.perform(get("/api/printers/p2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.printer.ip").value("192.168.10.22"))
                .andExpect(jsonPath("$.queue", hasSize(4)))
                .andExpect(jsonPath("$.queue[0].status").value("printing"))
                .andExpect(jsonPath("$.errors[0].printerId").value("p2"));
        mvc.perform(get("/api/printers/nope")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GET /api/jobs と /api/errors にはプリンター名が付く")
    void jobsAndErrors() throws Exception {
        mvc.perform(get("/api/jobs"))
                .andExpect(jsonPath("$", hasSize(12)))
                .andExpect(jsonPath("$[0].printerName").value("総務部 複合機"));
        mvc.perform(get("/api/jobs").param("status", "done"))
                .andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/errors").param("level", "error").param("unresolved", "true"))
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].printerName").exists());
    }

    @Test
    @DisplayName("操作は 204。その後の GET に反映される")
    void actions() throws Exception {
        mvc.perform(post("/api/printers/p5/paper/refill")).andExpect(status().isNoContent());
        mvc.perform(get("/api/printers/p5")).andExpect(jsonPath("$.printer.status").value("idle"));

        mvc.perform(post("/api/jobs/j204/move").param("direction", "up")).andExpect(status().isNoContent());
        mvc.perform(get("/api/printers/p2")).andExpect(jsonPath("$.queue[2].id").value("j204"));

        mvc.perform(post("/api/jobs/j203/cancel")).andExpect(status().isNoContent());
        mvc.perform(post("/api/simulation/stop")).andExpect(status().isNoContent());
        mvc.perform(get("/api/summary")).andExpect(jsonPath("$.running").value(false));
    }

    @Test
    @DisplayName("テスト印刷の追加は 201 で作成したジョブを返す")
    void addJob() throws Exception {
        mvc.perform(post("/api/printers/p6/jobs"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.printerName").value("会議室A プリンター"))
                .andExpect(jsonPath("$.status").value("waiting"));
    }

    @Test
    @DisplayName("パラメーターが正しくないと 400、ない ID は 404")
    void badRequests() throws Exception {
        mvc.perform(post("/api/printers/p2/toner/purple/replace")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/jobs/j204/move").param("direction", "left")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/jobs/nope/cancel")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("POST /api/printers で登録すると 201 で作成したプリンターを返し、一覧に増える")
    void addPrinter() throws Exception {
        String body = """
                {"name":"人事部 複合機","model":"LX-5200C","location":"本社 2F 人事部",
                 "ip":"192.168.10.30","color":true,"paperCapacity":500}""";
        mvc.perform(post("/api/printers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("p9"))
                .andExpect(jsonPath("$.status").value("idle"));
        mvc.perform(get("/api/printers")).andExpect(jsonPath("$", hasSize(9)));
        // 同じ IP は 409、形が正しくなければ 400
        mvc.perform(post("/api/printers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/printers").contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("192.168.10.30", "abc")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("DELETE /api/printers/{id} は 204。印刷中は 409、ない ID は 404")
    void removePrinter() throws Exception {
        mvc.perform(delete("/api/printers/p6")).andExpect(status().isNoContent());
        mvc.perform(get("/api/printers/p6")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/printers/p1")).andExpect(status().isConflict());
        mvc.perform(delete("/api/printers/nope")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PUT /api/printers/{id} で更新すると 200 で更新後のプリンターを返す。同じ IP は 409、ない ID は 404")
    void updatePrinter() throws Exception {
        String body = """
                {"name":"会議室B プリンター","model":"LX-1300C","location":"本社 2F 会議室B",
                 "ip":"192.168.10.40","color":true,"paperCapacity":250}""";
        mvc.perform(put("/api/printers/p6").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("p6"))
                .andExpect(jsonPath("$.name").value("会議室B プリンター"));
        mvc.perform(get("/api/printers/p6")).andExpect(jsonPath("$.printer.ip").value("192.168.10.40"));
        mvc.perform(put("/api/printers/p6").contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("192.168.10.40", "192.168.10.21")))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/printers/nope").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
    }
}
