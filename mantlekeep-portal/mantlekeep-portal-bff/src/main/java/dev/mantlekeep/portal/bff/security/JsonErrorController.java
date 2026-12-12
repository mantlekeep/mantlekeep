package dev.mantlekeep.portal.bff.security;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * What any error the BFF has is: a status and one JSON word, whatever the caller asked for. This BFF holds no page, so
 * Spring Boot's generated HTML error page (which a browser asking for HTML would get) is replaced.
 */
@RestController
public class JsonErrorController implements ErrorController {

    @RequestMapping("${server.error.path:/error}")
    public ResponseEntity<Map<String, String>> error(HttpServletRequest request) {
        Object raised = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        HttpStatus status = raised instanceof Integer code && HttpStatus.resolve(code) != null
                ? HttpStatus.valueOf(code) : HttpStatus.INTERNAL_SERVER_ERROR;
        return ResponseEntity.status(status).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(Map.of("error", status.getReasonPhrase().toLowerCase(java.util.Locale.ROOT)));
    }
}
