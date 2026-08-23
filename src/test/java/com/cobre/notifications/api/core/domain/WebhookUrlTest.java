package com.cobre.notifications.api.core.domain;

import com.cobre.notifications.api.core.domain.exception.InvalidRequestException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebhookUrlTest {

    @Test
    void acceptsAValidPublicHttpsUrl() {
        WebhookUrl url = WebhookUrl.of("https://example.com/hooks/cobre");

        assertThat(url.value()).isEqualTo("https://example.com/hooks/cobre");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "http://example.com/hooks",   // non-https scheme
        "ftp://example.com/hooks",
        "file:///etc/passwd"
    })
    void rejectsNonHttpsSchemes(String rawUrl) {
        assertThatThrownBy(() -> WebhookUrl.of(rawUrl))
            .isInstanceOf(InvalidRequestException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://localhost/hooks",
        "https://127.0.0.1/hooks",
        "https://169.254.169.254/latest/meta-data", // cloud metadata endpoint
        "https://10.0.0.5/hooks",                   // 10.0.0.0/8
        "https://172.16.0.5/hooks",                 // 172.16.0.0/12
        "https://192.168.1.5/hooks",                // 192.168.0.0/16
        "https://[::1]/hooks"                       // IPv6 loopback
    })
    void rejectsUrlsTargetingInternalOrPrivateNetworkDestinations(String rawUrl) {
        assertThatThrownBy(() -> WebhookUrl.of(rawUrl))
            .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void rejectsMalformedUrls() {
        assertThatThrownBy(() -> WebhookUrl.of("not a url"))
            .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void rejectsBlankOrNullUrls() {
        assertThatThrownBy(() -> WebhookUrl.of(""))
            .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> WebhookUrl.of(null))
            .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void errorMessageDoesNotLeakInternalDetails() {
        assertThatThrownBy(() -> WebhookUrl.of("https://169.254.169.254/latest/meta-data"))
            .isInstanceOf(InvalidRequestException.class)
            .hasMessageNotContaining("169.254.169.254");
    }
}
