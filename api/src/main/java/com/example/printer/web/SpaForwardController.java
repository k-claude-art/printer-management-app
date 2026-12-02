package com.example.printer.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 公開時は Angular の画面もこのサーバーから返す（static/ に入れた index.html など）。
 * 画面の URL（/printers/p3 など）を直接開いたり再読み込みしたりしたときも、
 * index.html を返して Angular に画面を切り替えてもらう。
 * URL は Angular の app.routes.ts に合わせる。/ は Spring Boot が static/index.html を自動で返す。
 *
 * 開発中（npm start）は Angular の開発サーバーが画面を返すので、ここは使われない。
 */
@Controller
public class SpaForwardController {

    @GetMapping({"/printers/{id}", "/jobs", "/errors"})
    public String forward() {
        return "forward:/index.html";
    }
}
