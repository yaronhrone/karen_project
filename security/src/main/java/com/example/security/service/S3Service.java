package com.example.security.service;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.util.UUID;

/**
 * Product image storage. Replaces Cloudinary - uploads/deletes objects
 * directly in the keren-diamonds-product-images S3 bucket. No access keys
 * anywhere in this app: S3Client uses the default AWS credential provider
 * chain, which resolves to the EC2 instance's IAM role in production and
 * the local AWS CLI profile for local dev.
 */
@Service
public class S3Service {

    @Value("${aws.s3.bucket}")
    private String bucket;
    @Value("${aws.s3.region}")
    private String region;

    // Local testing only (AWS_S3_FAKE_UPLOAD=true): the picked photo is accepted
    // but neither uploaded nor stored, so product/box forms can be tried without
    // AWS credentials. The product is then saved with no image of its own. Off
    // unless explicitly turned on - production never sets it.
    @Value("${aws.s3.fake-upload:false}")
    private boolean fakeUpload;

    private S3Client s3Client;

    @PostConstruct
    private void init() {
        s3Client = S3Client.builder().region(Region.of(region)).build();
    }

    /** Thrown for a file that is not a supported picture; the message is shown to the admin as is. */
    public static class InvalidImageException extends IllegalArgumentException {
        public InvalidImageException(String message) {
            super(message);
        }
    }

    public UploadResult upload(MultipartFile file) throws IOException {
        // The browser's content type and the file name are only claims. The kind of picture is
        // decided from the first bytes of the file, and that is what gets stored and served.
        byte[] bytes = file.getBytes();
        ImageType type = detect(bytes);
        if (fakeUpload) {
            return new UploadResult(null, null);
        }
        String key = "products/" + UUID.randomUUID() + type.extension;
        s3Client.putObject(
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(key)
                        .contentType(type.contentType)
                        // Safe to cache for a year: every upload gets a new UUID key,
                        // so a replaced photo is a new URL.
                        .cacheControl("public, max-age=31536000, immutable")
                        .build(),
                // From bytes (not a stream) so the SDK can resend it if a connection drops mid-upload.
                RequestBody.fromBytes(bytes)
        );
        String url = "https://" + bucket + ".s3." + region + ".amazonaws.com/" + key;
        return new UploadResult(url, key);
    }

    enum ImageType {
        JPEG("image/jpeg", ".jpg"), PNG("image/png", ".png"), WEBP("image/webp", ".webp"), GIF("image/gif", ".gif");
        final String contentType;
        final String extension;
        ImageType(String contentType, String extension) {
            this.contentType = contentType;
            this.extension = extension;
        }
    }

    static ImageType detect(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return ImageType.JPEG;
        }
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return ImageType.PNG;
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return ImageType.WEBP;
        }
        if (b.length >= 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8'
                && (b[4] == '7' || b[4] == '9') && b[5] == 'a') {
            return ImageType.GIF;
        }
        if (b.length >= 12 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') {
            throw new InvalidImageException("תמונות מסוג HEIC (אייפון) אינן נתמכות. שמרו את התמונה כ-JPG או PNG ונסו שוב.");
        }
        throw new InvalidImageException("הקובץ אינו תמונה נתמכת. יש להעלות קובץ JPG, PNG, WebP או GIF.");
    }

    // key is what upload() returned as UploadResult.key() - stored in the
    // item's delete_img_id column (same column Cloudinary's public_id used
    // to live in; repurposed rather than adding a new one).
    public void delete(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    }

    public record UploadResult(String url, String key) {}
}
