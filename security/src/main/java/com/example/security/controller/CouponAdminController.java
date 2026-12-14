package com.example.security.controller;

import com.example.security.model.CouponAdminRequest;
import com.example.security.model.CouponAdminView;
import com.example.security.service.CouponService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Keren's coupon page. Admin only, twice over: SecurityConfigure guards every
// /admin/** path, and each method here asks for the ADMIN authority again.
// Coupons are never deleted - only switched off - so the usage history stays.
@RestController
@RequestMapping("/admin/coupons")
public class CouponAdminController {

    @Autowired
    private CouponService couponService;

    @PreAuthorize("hasAuthority('ADMIN')")
    @GetMapping
    public ResponseEntity<List<CouponAdminView>> list() {
        return ResponseEntity.ok(couponService.listForAdmin());
    }

    @PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping
    public ResponseEntity<String> create(@RequestBody CouponAdminRequest request) {
        try {
            couponService.create(request);
            return ResponseEntity.ok("Coupon created");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PreAuthorize("hasAuthority('ADMIN')")
    @PutMapping("/{code}")
    public ResponseEntity<String> update(@PathVariable String code, @RequestBody CouponAdminRequest request) {
        try {
            couponService.update(code, request);
            return ResponseEntity.ok("Coupon updated");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PreAuthorize("hasAuthority('ADMIN')")
    @PutMapping("/{code}/active")
    public ResponseEntity<String> setActive(@PathVariable String code, @RequestParam boolean active) {
        try {
            couponService.setActive(code, active);
            return ResponseEntity.ok("Coupon updated");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
