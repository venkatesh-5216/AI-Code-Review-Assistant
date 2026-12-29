package com.codereview.backend.controller;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@Profile("!bootstrap")
public class WebRoutes {
    @GetMapping({"/login", "/register", "/forgot-password", "/reset-password", "/dashboard",
            "/profile", "/reviews", "/reviews/new", "/reviews/{id:[0-9]+}", "/workspaces"})
    public String app() {
        return "forward:/index.html";
    }
}
