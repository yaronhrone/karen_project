package com.example.security.controller;

import com.example.security.model.Promotion;
import com.example.security.service.PromotionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// The promotions strip on the home page. Public (SecurityConfigure), read-only.
@RestController
@RequestMapping("/promotions")
public class PromotionController {

    @Autowired
    private PromotionService promotionService;

    @GetMapping
    public ResponseEntity<List<Promotion>> active() {
        return ResponseEntity.ok(promotionService.listActive());
    }
}
