package com.example.printer.web;

import com.example.printer.model.NewPrinter;
import com.example.printer.model.Printer;
import com.example.printer.model.TonerColor;
import com.example.printer.service.BadRequestException;
import com.example.printer.service.PrinterQueryService;
import com.example.printer.service.PrinterSimulator;
import com.example.printer.view.Views.ErrorView;
import com.example.printer.view.Views.JobView;
import com.example.printer.view.Views.PrinterDetail;
import com.example.printer.view.Views.PrinterListItem;
import com.example.printer.view.Views.Summary;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * プリンター管理の REST API。
 * 取得（GET）は画面ごとに必要な分だけ返す。操作（POST）は 204 No Content を返し、
 * 画面側はその後で自分に必要なデータを取り直す。
 */
@RestController
@RequestMapping("/api")
public class PrinterController {

    private final PrinterSimulator sim;
    private final PrinterQueryService query;

    public PrinterController(PrinterSimulator sim, PrinterQueryService query) {
        this.sim = sim;
        this.query = query;
    }

    // ---- 取得 ----

    /** サイドバー・ダッシュボード上部の集計 */
    @GetMapping("/summary")
    public Summary summary() {
        return query.summary();
    }

    /** ダッシュボードのカード一覧。status と q で絞り込み */
    @GetMapping("/printers")
    public List<PrinterListItem> printers(@RequestParam(defaultValue = "all") String status,
                                          @RequestParam(required = false) String q) {
        return query.printers(status, q);
    }

    /** プリンター詳細（キュー・最近の履歴・エラー履歴つき） */
    @GetMapping("/printers/{id}")
    public PrinterDetail printer(@PathVariable String id) {
        return query.printer(id);
    }

    @GetMapping("/jobs")
    public List<JobView> jobs(@RequestParam(defaultValue = "active") String status) {
        return query.jobs(status);
    }

    @GetMapping("/errors")
    public List<ErrorView> errors(@RequestParam(defaultValue = "all") String level,
                                  @RequestParam(defaultValue = "false") boolean unresolved) {
        return query.errors(level, unresolved);
    }

    // ---- プリンターの登録・更新・削除（設定画面） ----

    /** プリンターを登録する。入力が正しくなければ 400、同じ IP があれば 409 */
    @PostMapping("/printers")
    @ResponseStatus(HttpStatus.CREATED)
    public Printer addPrinter(@RequestBody NewPrinter req) {
        return sim.addPrinter(req);
    }

    /** プリンター情報を更新する。入力が正しくなければ 400、ほかのプリンターと同じ IP なら 409、ない ID は 404 */
    @PutMapping("/printers/{id}")
    public Printer updatePrinter(@PathVariable String id, @RequestBody NewPrinter req) {
        return sim.updatePrinter(id, req);
    }

    /** プリンターを削除する。印刷中なら 409 */
    @DeleteMapping("/printers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removePrinter(@PathVariable String id) {
        sim.removePrinter(id);
    }

    // ---- プリンターの操作 ----

    @PostMapping("/printers/{id}/jobs")
    @ResponseStatus(HttpStatus.CREATED)
    public JobView addTestJob(@PathVariable String id) {
        return JobView.of(sim.addTestJob(id), sim.printer(id).name());
    }

    @PostMapping("/printers/{id}/paper/refill")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void refillPaper(@PathVariable String id) {
        sim.refillPaper(id);
    }

    @PostMapping("/printers/{id}/toner/{color}/replace")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void replaceToner(@PathVariable String id, @PathVariable String color) {
        TonerColor c = TonerColor.fromKey(color)
                .orElseThrow(() -> new BadRequestException("トナーの色が正しくありません: " + color));
        sim.replaceToner(id, c);
    }

    @PostMapping("/printers/{id}/errors/clear")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearErrors(@PathVariable String id) {
        sim.clearErrors(id);
    }

    // ---- ジョブ・エラーの操作 ----

    @PostMapping("/jobs/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelJob(@PathVariable String id) {
        sim.cancelJob(id);
    }

    /** direction: up（順番を上げる）/ down（下げる） */
    @PostMapping("/jobs/{id}/move")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void moveJob(@PathVariable String id, @RequestParam String direction) {
        switch (direction) {
            case "up" -> sim.moveJob(id, -1);
            case "down" -> sim.moveJob(id, 1);
            default -> throw new BadRequestException("direction は up か down を指定してください: " + direction);
        }
    }

    @PostMapping("/errors/{id}/resolve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resolveError(@PathVariable String id) {
        sim.resolveError(id);
    }

    // ---- シミュレーション ----

    @PostMapping("/simulation/start")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void start() {
        sim.setRunning(true);
    }

    @PostMapping("/simulation/stop")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void stop() {
        sim.setRunning(false);
    }
}
