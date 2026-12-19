package com.example.security.controller;

import com.example.security.model.DeliveryCityRequest;
import com.example.security.model.DeliveryZoneRequest;
import com.example.security.model.DeliveryZoneView;
import com.example.security.service.DeliveryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Keren's delivery page. Admin only, twice over: SecurityConfigure guards every
// /admin/** path, and each method asks for the ADMIN authority again.
@RestController
@RequestMapping("/admin/delivery")
public class DeliveryAdminController {

    @Autowired
    private DeliveryService deliveryService;

    @PreAuthorize("hasAuthority('ADMIN')")
    @GetMapping
    public ResponseEntity<List<DeliveryZoneView>> zones() {
        return ResponseEntity.ok(deliveryService.zones());
    }

    @PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping("/zones")
    public ResponseEntity<String> createZone(@RequestBody DeliveryZoneRequest request) {
        try {
            deliveryService.createZone(request);
            return ResponseEntity.ok("Zone created");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PreAuthorize("hasAuthority('ADMIN')")
    @PutMapping("/zones/{id}")
    public ResponseEntity<String> updateZone(@PathVariable int id, @RequestBody DeliveryZoneRequest request) {
        try {
            deliveryService.updateZone(id, request);
            return ResponseEntity.ok("Zone updated");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping("/zones/{id}/cities")
    public ResponseEntity<String> addCity(@PathVariable int id, @RequestBody DeliveryCityRequest request) {
        try {
            deliveryService.addCity(id, request.city());
            return ResponseEntity.ok("City added");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // Takes a place off the list. Orders already placed keep their delivery details.
    @PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping("/cities/remove")
    public ResponseEntity<String> removeCity(@RequestBody DeliveryCityRequest request) {
        try {
            deliveryService.removeCity(request.city());
            return ResponseEntity.ok("City removed");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
