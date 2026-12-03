package com.jnu.campus.mutual.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * SPA 前端路由回退：/admin、/app、/elder 三个入口的深链接全部交给 Vue Router。
 * API 路径不受影响（独立前缀 /api）。
 */
@Controller
public class SpaController {

    @GetMapping({"/", "/admin", "/admin/", "/admin/**", "/app", "/app/", "/app/**",
            "/elder", "/elder/", "/elder/**"})
    public String forward() {
        return "forward:/index.html";
    }
}
