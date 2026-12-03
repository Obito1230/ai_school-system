package com.jnu.campus.mutual.web;

import com.jnu.campus.mutual.common.AuthContext;
import com.jnu.campus.mutual.service.AdminService;
import com.jnu.campus.mutual.service.AuthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class UserController {

    private final AuthService auth;
    private final AdminService admin;

    public UserController(AuthService auth, AdminService admin) {
        this.auth = auth;
        this.admin = admin;
    }

    @PostMapping("/users")
    public Map<String, Object> register(@RequestBody AuthService.RegisterIn body) {
        return auth.register(body);
    }

    @PostMapping("/users/login")
    public Map<String, Object> login(@RequestBody AuthService.LoginIn body) {
        return auth.login(body.getUsername(), body.getPassword());
    }

    @GetMapping("/users/me")
    public Map<String, Object> me() {
        return auth.me(AuthContext.require());
    }

    @GetMapping("/admin/users")
    public Map<String, Object> listUsers(@RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @RequestParam(required = false) String tenant_id) {
        return admin.listUsers(page, size, tenant_id);
    }
}
