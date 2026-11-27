package com.minipay.admin;

import com.minipay.security.CurrentUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Back office. SecurityConfig only lets tokens with scope "admin" reach /api/admin/**. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService admin;

    public AdminController(AdminService admin) {
        this.admin = admin;
    }

    @GetMapping("/overview")
    public AdminService.Overview overview(@AuthenticationPrincipal Jwt jwt,
                                          @RequestParam(defaultValue = "XAF") String currency) {
        return admin.overview(CurrentUser.id(jwt), currency.toUpperCase());
    }

    @GetMapping("/users")
    public List<AdminService.UserRow> users(@AuthenticationPrincipal Jwt jwt,
                                            @RequestParam(required = false) String q,
                                            @RequestParam(defaultValue = "100") int limit) {
        return admin.users(CurrentUser.id(jwt), q, limit);
    }

    @GetMapping("/transactions")
    public List<AdminService.TxRow> transactions(@AuthenticationPrincipal Jwt jwt,
                                                 @RequestParam(required = false) String type,
                                                 @RequestParam(defaultValue = "100") int limit) {
        return admin.transactions(CurrentUser.id(jwt), type, limit);
    }

    @PostMapping("/users/{id}/freeze")
    public AdminService.UserRow freeze(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return admin.setFrozen(CurrentUser.id(jwt), id, true);
    }

    @PostMapping("/users/{id}/unfreeze")
    public AdminService.UserRow unfreeze(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return admin.setFrozen(CurrentUser.id(jwt), id, false);
    }
}
