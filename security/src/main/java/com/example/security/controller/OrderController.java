package com.example.security.controller;


import com.example.security.model.AddBoxRequest;
import com.example.security.model.CouponRequest;
import com.example.security.model.DeliveryOption;
import com.example.security.model.DeliveryRequest;
import com.example.security.model.OrderDelivery;
import com.example.security.model.Order;
import com.example.security.model.ProductRequest;
import com.example.security.model.SendOrderRequest;
import com.example.security.model.UpdateBoxRequest;
import com.example.security.service.OrderService;
import com.example.security.service.OutOfStockException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/order")

public class OrderController {
    // Matches orders.note VARCHAR(500); checked here so the customer gets a
    // clear 400 instead of the DB rejecting it with a bare 500.
    private static final int MAX_NOTE_LENGTH = 500;

    @Autowired
    private OrderService orderService;

    @PostMapping("/{item_id}")
    @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
    public ResponseEntity<String> addItemOrder(Authentication authentication, @PathVariable (value = "item_id") int  itemId) {
        try {
            String response = orderService.addToOrder(authentication.getName(), itemId);
            if (response.contains("not found")) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
            }
            return ResponseEntity.ok().body(response);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }

    }
    @PostMapping("/box")
    @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
    public ResponseEntity<String> addBoxOrder(Authentication authentication, @RequestBody AddBoxRequest request) {
        try {
            return ResponseEntity.ok().body(orderService.addBoxToOrder(authentication.getName(), request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @PutMapping("/box/{order_item_id}")
    @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
    public ResponseEntity<String> updateBoxOrder(Authentication authentication,
                                                 @PathVariable(value = "order_item_id") int orderItemId,
                                                 @RequestBody UpdateBoxRequest request) {
        try {
            String response = orderService.updateBoxInOrder(authentication.getName(), orderItemId, request);
            if (response.contains("not found")) {
                return ResponseEntity.badRequest().body(response);
            }
            return ResponseEntity.ok().body(response);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @DeleteMapping("/box/{order_item_id}")
    @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
    public ResponseEntity<String> removeBoxOrder(Authentication authentication, @PathVariable(value = "order_item_id") int orderItemId) {
        try {
            String response = orderService.removeBoxFromOrder(authentication.getName(), orderItemId);
            if (response.contains("not found")) {
                return ResponseEntity.badRequest().body(response);
            }
            return ResponseEntity.ok().body(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    // Coupons are for signed-in customers only: like every /order endpoint,
    // this needs a logged-in user, and the once-per-customer rule is by account.
    @PostMapping("/coupon")
    @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
    public ResponseEntity<String> applyCoupon(Authentication authentication, @RequestBody(required = false) CouponRequest request) {
        try {
            return ResponseEntity.ok().body(orderService.applyCoupon(authentication.getName(), request == null ? null : request.code()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @DeleteMapping("/coupon")
    @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
    public ResponseEntity<String> removeCoupon(Authentication authentication) {
        try {
            return ResponseEntity.ok().body(orderService.removeCoupon(authentication.getName()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    // Delivery: the places the customer can pick, their last delivery (to fill the form in),
    // choosing delivery for the open order, and going back to pickup.
    @GetMapping("/delivery/cities")
    @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
    public ResponseEntity<List<DeliveryOption>> deliveryCities() {
        return ResponseEntity.ok(orderService.deliveryOptions());
    }

    @GetMapping("/delivery/last")
    @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
    public ResponseEntity<OrderDelivery> lastDelivery(Authentication authentication) {
        return ResponseEntity.ok(orderService.lastDelivery(authentication.getName()));
    }

    @PutMapping("/delivery")
    @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
    public ResponseEntity<String> setDelivery(Authentication authentication, @RequestBody DeliveryRequest request) {
        try {
            return ResponseEntity.ok().body(orderService.setDelivery(authentication.getName(), request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @DeleteMapping("/delivery")
    @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
    public ResponseEntity<String> removeDelivery(Authentication authentication) {
        try {
            return ResponseEntity.ok().body(orderService.removeDelivery(authentication.getName()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
    public ResponseEntity<List<Order>> getOrder(Authentication authentication) {
        try {
            return ResponseEntity.ok().body(orderService.getAllOrderByEmail(authentication.getName()));
        } catch (Exception e) {
            // Was silent - a customer hit a frontend crash traced back to
            // this endpoint returning something other than an array, with
            // zero server-side trace of why. Logging the actual exception
            // (not just e.getMessage(), which is null for several common
            // exception types) so a repeat is actually diagnosable.
            e.printStackTrace();
            return new ResponseEntity(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
    @PutMapping
    @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
    public ResponseEntity<String> updateOrder(Authentication authentication,
                                              @RequestBody(required = false) SendOrderRequest request) {
        try {
            String note = request != null ? request.note() : null;
            if (note != null && note.length() > MAX_NOTE_LENGTH) {
                return ResponseEntity.badRequest().body("ההערה ארוכה מדי - עד " + MAX_NOTE_LENGTH + " תווים");
            }
            String response = orderService.changeOrderStatus(authentication.getName(), note);

            return ResponseEntity.ok().body(response);
        }  catch (OutOfStockException e) {
            // 409: the order is fine, the shop just ran out of something in it.
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        }  catch (IllegalArgumentException e) {
            // e.g. the coupon on the order is no longer valid.
            return ResponseEntity.badRequest().body(e.getMessage());
        }  catch (Exception e) {
            return new ResponseEntity(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }

    }
    @DeleteMapping("item/{item_id}")
    @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
    public ResponseEntity<String> removeOrderItem(Authentication authentication, @PathVariable (value = "item_id" ) int itemId) {
        try {
            String response = orderService.removeItemFromOrder(authentication.getName(), itemId);
            if (response.contains("not found")) {
                return new ResponseEntity(response, HttpStatus.BAD_REQUEST);
            }
            return ResponseEntity.ok().body(response);
        } catch (Exception e) {
            return new ResponseEntity(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
        @DeleteMapping("/{id}")
        @PreAuthorize("hasAnyAuthority('USER','ADMIN')")
        public ResponseEntity<String> deleteOrder(Authentication authentication, @PathVariable int id){
        try {
            boolean isAdmin = authentication.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .anyMatch(a -> a.equals("ADMIN"));
            String result = orderService.deleteOrder(id, authentication.getName(), isAdmin);
            if (result.contains("not found")) {
                return new ResponseEntity(result, HttpStatus.BAD_REQUEST);
            }
            if (result.contains("Not authorized")) {
                return new ResponseEntity(result, HttpStatus.FORBIDDEN);
            }

        return new ResponseEntity<>(result,HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
        }

}
