package com.cobre.notifications.api.core.domain;

import com.cobre.notifications.api.core.domain.exception.InvalidRequestException;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;

/**
 * A destination webhook URL that has already passed SSRF validation. It is impossible to hold an
 * invalid {@code WebhookUrl} instance: the compact constructor rejects anything that fails the
 * rules below, so every caller downstream can trust the value without re-checking it.
 *
 * <p>Rules (mirrors api-spec-funcional.md "Validación de URL de webhook"):
 * <ul>
 *   <li>Scheme must be {@code https}.</li>
 *   <li>Host must not be {@code localhost}.</li>
 *   <li>Host must not resolve to a loopback, private (site-local), or link-local address
 *       (link-local covers the {@code 169.254.169.254} cloud metadata endpoint), nor to IPv6
 *       loopback/private ranges.</li>
 * </ul>
 */
public record WebhookUrl(String value) {

    private static final String GENERIC_REJECTION_MESSAGE =
        "webhook_url is not a valid destination: it must be an https URL that does not target an "
            + "internal or private network address";

    public WebhookUrl {
        validate(value);
    }

    public static WebhookUrl of(String rawUrl) {
        return new WebhookUrl(rawUrl);
    }

    private static void validate(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new InvalidRequestException(GENERIC_REJECTION_MESSAGE);
        }

        URI uri;
        try {
            uri = new URI(rawUrl);
        } catch (URISyntaxException e) {
            throw new InvalidRequestException(GENERIC_REJECTION_MESSAGE);
        }

        String scheme = uri.getScheme();
        if (scheme == null || !scheme.equalsIgnoreCase("https")) {
            throw new InvalidRequestException(GENERIC_REJECTION_MESSAGE);
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new InvalidRequestException(GENERIC_REJECTION_MESSAGE);
        }

        if (host.equalsIgnoreCase("localhost")) {
            throw new InvalidRequestException(GENERIC_REJECTION_MESSAGE);
        }

        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                if (address.isLoopbackAddress()
                    || address.isSiteLocalAddress()
                    || address.isLinkLocalAddress()
                    || address.isAnyLocalAddress()) {
                    throw new InvalidRequestException(GENERIC_REJECTION_MESSAGE);
                }
            }
        } catch (UnknownHostException e) {
            throw new InvalidRequestException(GENERIC_REJECTION_MESSAGE);
        }
    }
}
