package com.connectly.common.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class FrontendController {
    @GetMapping({"/login", "/register", "/search", "/requests", "/messages/{id:[0-9]+}"})
    public String index() {
        return "forward:/index.html";
    }
}
