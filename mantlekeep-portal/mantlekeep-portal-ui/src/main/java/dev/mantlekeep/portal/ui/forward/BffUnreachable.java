package dev.mantlekeep.portal.ui.forward;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.client.ResourceAccessException;

/**
 * The BFF does not answer: that is a 502 in words for its paths ({@code /api}, {@code /apps}), never a stack trace and never
 * this app going down. The shell reads a 502 as "sign-in unavailable" and asks again; this app stays ready and serves the shell.
 */
@ControllerAdvice
public class BffUnreachable {

    private static final Logger LOG = LoggerFactory.getLogger(BffUnreachable.class);

    @ExceptionHandler(ResourceAccessException.class)
    public ResponseEntity<Map<String, String>> bffDoesNotAnswer(ResourceAccessException failure) {
        LOG.warn("the portal's BFF did not answer: {}", failure.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("error", "the portal's API is not answering"));
    }
}
