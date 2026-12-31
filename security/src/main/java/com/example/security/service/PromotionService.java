package com.example.security.service;

import com.example.security.model.Promotion;
import com.example.security.model.PromotionRequest;
import com.example.security.repository.PromotionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

@Service
public class PromotionService {
    static final int MAX_TITLE = 100;
    static final int MAX_TEXT = 500;
    static final int MAX_COUPON = 50;

    @Autowired
    private PromotionRepository repository;
    @Autowired
    private S3Service s3Service;

    public List<Promotion> listActive() {
        return repository.findActive(LocalDate.now());
    }

    public List<Promotion> listAll() {
        return repository.findAll();
    }

    public void create(PromotionRequest request, MultipartFile file, MultipartFile background) throws IOException {
        validate(request);
        S3Service.UploadResult picture = upload(file);
        S3Service.UploadResult back = upload(background);
        repository.insert(build(0, request, picture == null ? null : picture.url(), picture == null ? null : picture.key(),
                back == null ? null : back.url(), back == null ? null : back.key()));
    }

    // A new picture replaces the old one (which is then deleted from storage);
    // without one the promotion keeps its picture, unless she asked to remove it.
    public void update(int id, PromotionRequest request, MultipartFile file, MultipartFile background) throws IOException {
        Promotion existing = repository.find(id);
        if (existing == null) {
            throw new IllegalArgumentException("המבצע לא קיים");
        }
        validate(request);
        String image = existing.image();
        String imageKey = existing.deleteImgId();
        String backImage = existing.backgroundImage();
        String backKey = existing.backgroundImgId();
        S3Service.UploadResult picture = upload(file);
        S3Service.UploadResult back = upload(background);
        if (picture != null) {
            deleteImage(imageKey);
            image = picture.url();
            imageKey = picture.key();
        } else if (Boolean.TRUE.equals(request.removeImage())) {
            deleteImage(imageKey);
            image = null;
            imageKey = null;
        }
        if (back != null) {
            deleteImage(backKey);
            backImage = back.url();
            backKey = back.key();
        } else if (Boolean.TRUE.equals(request.removeBackgroundImage())) {
            deleteImage(backKey);
            backImage = null;
            backKey = null;
        }
        repository.update(build(id, request, image, imageKey, backImage, backKey));
    }

    private S3Service.UploadResult upload(MultipartFile file) throws IOException {
        return file == null || file.isEmpty() ? null : s3Service.upload(file);
    }

    public void delete(int id) {
        Promotion existing = repository.find(id);
        if (existing == null) {
            throw new IllegalArgumentException("המבצע לא קיים");
        }
        repository.delete(id);
        deleteImage(existing.deleteImgId());
        deleteImage(existing.backgroundImgId());
    }

    private void deleteImage(String key) {
        if (key != null && !key.isBlank()) {
            s3Service.delete(key);
        }
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    static void validate(PromotionRequest r) {
        if (r == null || clean(r.title()) == null) {
            throw new IllegalArgumentException("יש לכתוב כותרת למבצע");
        }
        if (r.title().trim().length() > MAX_TITLE) {
            throw new IllegalArgumentException("הכותרת ארוכה מדי (עד " + MAX_TITLE + " תווים)");
        }
        if (r.text() != null && r.text().trim().length() > MAX_TEXT) {
            throw new IllegalArgumentException("הטקסט ארוך מדי (עד " + MAX_TEXT + " תווים)");
        }
        if (r.couponCode() != null && r.couponCode().trim().length() > MAX_COUPON) {
            throw new IllegalArgumentException("קוד הקופון ארוך מדי");
        }
        if (r.backgroundColor() != null && !r.backgroundColor().isBlank()
                && !r.backgroundColor().trim().matches("#[0-9a-fA-F]{6}")) {
            throw new IllegalArgumentException("צבע הרקע לא תקין");
        }
        if (r.validFrom() != null && r.validUntil() != null && r.validUntil().isBefore(r.validFrom())) {
            throw new IllegalArgumentException("תאריך הסיום קודם לתאריך ההתחלה");
        }
    }

    private static Promotion build(int id, PromotionRequest r, String image, String imageKey, String backImage, String backKey) {
        String code = clean(r.couponCode());
        return new Promotion(id, r.title().trim(), clean(r.text()), image, imageKey,
                code == null ? null : code.toUpperCase(), r.itemId(), r.active() == null || r.active(),
                r.validFrom(), r.validUntil(), r.sortOrder() == null ? 0 : r.sortOrder(),
                clean(r.backgroundColor()), backImage, backKey);
    }
}
