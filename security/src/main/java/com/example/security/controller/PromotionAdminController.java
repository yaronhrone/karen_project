package com.example.security.controller;

import com.example.security.model.Promotion;
import com.example.security.model.PromotionRequest;
import com.example.security.service.PromotionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

// Keren's promotions page. Admin only, twice over: SecurityConfigure guards every
// /admin/** path, and each method here asks for the ADMIN authority again.
@RestController
@RequestMapping("/admin/promotions")
public class PromotionAdminController {

    @Autowired
    private PromotionService promotionService;

    @PreAuthorize("hasAuthority('ADMIN')")
    @GetMapping
    public ResponseEntity<List<Promotion>> list() {
        return ResponseEntity.ok(promotionService.listAll());
    }

    @PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<String> create(@RequestPart("promotion") PromotionRequest request,
                                         @RequestPart(value = "file", required = false) MultipartFile file,
                                         @RequestPart(value = "background", required = false) MultipartFile background) {
        try {
            promotionService.create(request, file, background);
            return ResponseEntity.ok("Promotion created");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("שמירת המבצע נכשלה");
        }
    }

    @PreAuthorize("hasAuthority('ADMIN')")
    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<String> update(@PathVariable int id, @RequestPart("promotion") PromotionRequest request,
                                         @RequestPart(value = "file", required = false) MultipartFile file,
                                         @RequestPart(value = "background", required = false) MultipartFile background) {
        try {
            promotionService.update(id, request, file, background);
            return ResponseEntity.ok("Promotion updated");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("שמירת המבצע נכשלה");
        }
    }

    @PreAuthorize("hasAuthority('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<String> delete(@PathVariable int id) {
        try {
            promotionService.delete(id);
            return ResponseEntity.ok("Promotion deleted");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
