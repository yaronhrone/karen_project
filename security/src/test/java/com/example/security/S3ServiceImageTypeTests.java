package com.example.security;

import com.example.security.service.S3Service;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The picture type is decided from the file's first bytes, not from the browser's
// content type or the file name. (fake-upload mode: nothing is sent to S3.)
class S3ServiceImageTypeTests {

    private static S3Service service() {
        S3Service s = new S3Service();
        ReflectionTestUtils.setField(s, "fakeUpload", true);
        return s;
    }

    private static MockMultipartFile file(String name, String type, byte[] bytes) {
        return new MockMultipartFile("file", name, type, bytes);
    }

    private static byte[] withPrefix(int... prefix) {
        byte[] b = new byte[64];
        for (int i = 0; i < prefix.length; i++) {
            b[i] = (byte) prefix[i];
        }
        return b;
    }

    @Test
    void realPictureTypesAreAccepted() {
        S3Service s = service();
        assertDoesNotThrow(() -> s.upload(file("a.jpg", "image/jpeg", withPrefix(0xFF, 0xD8, 0xFF, 0xE0))));
        assertDoesNotThrow(() -> s.upload(file("a.png", "image/png", withPrefix(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A))));
        assertDoesNotThrow(() -> s.upload(file("a.webp", "image/webp", withPrefix('R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'))));
        assertDoesNotThrow(() -> s.upload(file("a.gif", "image/gif", withPrefix('G', 'I', 'F', '8', '9', 'a'))));
    }

    @Test
    void theClaimedTypeAndNameAreIgnored() {
        S3Service s = service();
        // a PNG sent as ".jpg" / "text/plain" is still a fine picture
        assertDoesNotThrow(() -> s.upload(file("a.jpg", "text/plain", withPrefix(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A))));
        // HTML, a script or an executable dressed up as a JPEG is not
        assertThrows(S3Service.InvalidImageException.class,
                () -> s.upload(file("a.jpg", "image/jpeg", "<script>alert(1)</script>".getBytes())));
        assertThrows(S3Service.InvalidImageException.class,
                () -> s.upload(file("a.jpg", "image/jpeg", "import os\nprint('hi')\n".getBytes())));
        assertThrows(S3Service.InvalidImageException.class,
                () -> s.upload(file("a.png", "image/png", withPrefix('M', 'Z'))));
    }

    @Test
    void emptyAndTinyFilesAreRejected() {
        S3Service s = service();
        assertThrows(S3Service.InvalidImageException.class, () -> s.upload(file("a.jpg", "image/jpeg", new byte[0])));
        assertThrows(S3Service.InvalidImageException.class, () -> s.upload(file("a.jpg", "image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8})));
    }

    @Test
    void heicGetsItsOwnClearMessage() {
        S3Service s = service();
        S3Service.InvalidImageException e = assertThrows(S3Service.InvalidImageException.class,
                () -> s.upload(file("IMG.heic", "image/heic", withPrefix(0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'h', 'e', 'i', 'c'))));
        assertTrue(e.getMessage().contains("HEIC"));
    }
}
