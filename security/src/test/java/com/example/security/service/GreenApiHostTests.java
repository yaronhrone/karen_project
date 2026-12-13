package com.example.security.service;

import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

// Which GreenAPI host is called for an instance - the wrong one made every
// new-order WhatsApp to Keren fail silently.
class GreenApiHostTests {

    @Test
    void aNewInstanceUsesItsOwnHost() {
        assertThat(WhatsAppNotificationService.apiBaseUrl("7107123456", "")).isEqualTo(URI.create("https://7107.api.greenapi.com"));
        assertThat(WhatsAppNotificationService.apiBaseUrl("7103999999", null)).isEqualTo(URI.create("https://7103.api.greenapi.com"));
    }

    @Test
    void anOldInstanceKeepsTheOldHost() {
        assertThat(WhatsAppNotificationService.apiBaseUrl("1101234567", "")).isEqualTo(URI.create("https://api.green-api.com"));
    }

    @Test
    void anExplicitHostWins() {
        assertThat(WhatsAppNotificationService.apiBaseUrl("7107123456", " https://example.test ")).isEqualTo(URI.create("https://example.test"));
    }
}
