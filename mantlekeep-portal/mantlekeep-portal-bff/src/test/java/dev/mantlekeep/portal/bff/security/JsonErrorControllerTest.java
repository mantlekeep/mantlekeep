package dev.mantlekeep.portal.bff.security;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

/** The BFF holds no page: an error is a status and one JSON word, even for a browser that asked for HTML. */
class JsonErrorControllerTest {

    private final JsonErrorController errors = new JsonErrorController();

    @Test
    void aNotFoundIsJsonAndNotAGeneratedPage() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/error");
        request.addHeader("Accept", "text/html");
        request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, 404);
        var answer = errors.error(request);
        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(answer.getHeaders().getContentType().toString()).isEqualTo("application/json");
        assertThat(answer.getBody()).containsEntry("error", "not found");
    }

    @Test
    void noStatusRaisedIsAServerError() {
        assertThat(errors.error(new MockHttpServletRequest("GET", "/error")).getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
