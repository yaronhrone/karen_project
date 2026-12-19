package com.example.security.service;

import com.example.security.model.*;
import com.example.security.repository.DeliveryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

// Delivery areas, prices and the rules for a delivery order. The price is
// always taken from here (never from what the browser sends).
@Service
public class DeliveryService {
    private static final BigDecimal MAX_PRICE = new BigDecimal("1000");
    private static final int MAX_ADDRESS = 255;
    private static final int MAX_NOTE = 300;

    @Autowired
    private DeliveryRepository deliveryRepository;

    static String cleanName(String text) {
        return text == null ? "" : text.trim().replaceAll("\\s+", " ");
    }

    public List<DeliveryOption> options() {
        return deliveryRepository.activeOptions();
    }

    // The place's price, or an IllegalArgumentException with the sentence the customer sees.
    public DeliveryOption requireServed(String rawCity) {
        String city = cleanName(rawCity);
        if (city.isEmpty()) {
            throw new IllegalArgumentException("יש לבחור ישוב למשלוח");
        }
        DeliveryOption option = deliveryRepository.optionFor(city);
        if (option == null) {
            throw new IllegalArgumentException("אין משלוח לישוב הזה - אפשר לבחור באיסוף עצמי");
        }
        return option;
    }

    // The order's goods (after any coupon) must reach the area's minimum.
    static void checkMinimum(DeliveryOption option, BigDecimal goodsTotal) {
        if (option.minOrder() != null && goodsTotal.compareTo(option.minOrder()) < 0) {
            throw new IllegalArgumentException("משלוח לישוב הזה מתחיל בהזמנה של ₪" + option.minOrder().stripTrailingZeros().toPlainString());
        }
    }

    // Turns what the customer typed into the saved delivery. The address may be empty.
    public static OrderDelivery build(DeliveryOption option, DeliveryRequest request) {
        String address = request.address() == null ? "" : request.address().trim();
        String note = request.note() == null ? "" : request.note().trim();
        if (address.length() > MAX_ADDRESS) {
            throw new IllegalArgumentException("הכתובת ארוכה מדי");
        }
        if (note.length() > MAX_NOTE) {
            throw new IllegalArgumentException("ההערה למשלוח ארוכה מדי - עד " + MAX_NOTE + " תווים");
        }
        return new OrderDelivery(option.city(), address.isEmpty() ? null : address, note.isEmpty() ? null : note, option.price());
    }

    // ---- Keren's page ----

    public List<DeliveryZoneView> zones() {
        return deliveryRepository.zones();
    }

    public int createZone(DeliveryZoneRequest r) {
        String name = cleanName(r.getName());
        BigDecimal[] money = checkZone(name, r);
        return deliveryRepository.createZone(name, money[0], money[1]);
    }

    public void updateZone(int id, DeliveryZoneRequest r) {
        if (!deliveryRepository.zoneExists(id)) {
            throw new IllegalArgumentException("האזור לא נמצא");
        }
        String name = cleanName(r.getName());
        BigDecimal[] money = checkZone(name, r);
        deliveryRepository.updateZone(id, name, money[0], money[1], r.getActive() == null || r.getActive());
    }

    // Returns {price, minOrder}.
    private static BigDecimal[] checkZone(String name, DeliveryZoneRequest r) {
        if (name.isEmpty() || name.length() > 100) {
            throw new IllegalArgumentException("שם האזור חסר או ארוך מדי");
        }
        if (r.getPrice() == null || r.getPrice().signum() < 0 || r.getPrice().compareTo(MAX_PRICE) > 0) {
            throw new IllegalArgumentException("מחיר המשלוח חייב להיות בין 0 ל-" + MAX_PRICE);
        }
        BigDecimal min = r.getMinOrder() == null ? BigDecimal.ZERO : r.getMinOrder();
        if (min.signum() < 0 || min.compareTo(new BigDecimal("100000")) > 0) {
            throw new IllegalArgumentException("מינימום ההזמנה לא תקין");
        }
        return new BigDecimal[]{r.getPrice().setScale(2, RoundingMode.HALF_UP), min.setScale(2, RoundingMode.HALF_UP)};
    }

    public void addCity(int zoneId, String rawCity) {
        String city = cleanName(rawCity);
        if (city.length() < 2 || city.length() > 60) {
            throw new IllegalArgumentException("שם הישוב חסר או ארוך מדי");
        }
        if (!deliveryRepository.zoneExists(zoneId)) {
            throw new IllegalArgumentException("האזור לא נמצא");
        }
        if (deliveryRepository.cityExists(city)) {
            throw new IllegalArgumentException("הישוב הזה כבר קיים ברשימה");
        }
        deliveryRepository.addCity(city, zoneId);
    }

    public void removeCity(String rawCity) {
        if (deliveryRepository.removeCity(cleanName(rawCity)) == 0) {
            throw new IllegalArgumentException("הישוב לא נמצא");
        }
    }
}
