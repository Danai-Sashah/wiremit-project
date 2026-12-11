package com.wiremit.transfers.dto;

import java.time.Instant;
import java.util.List;

/** Every error the API returns has this shape. */
public record ErrorResponse(
        int status,
        String error,
        String message,
        List<String> details,
        String path,
        Instant timestamp
) {
}
