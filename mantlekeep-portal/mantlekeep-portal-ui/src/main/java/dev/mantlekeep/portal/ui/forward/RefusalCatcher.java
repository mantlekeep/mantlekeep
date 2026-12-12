package dev.mantlekeep.portal.ui.forward;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * A response that lets a 401 or 403 be seen before the browser does. Once one is set, what follows (headers, body) is held
 * here, not sent: {@link #portalRefusal()} says whether it is the portal's own (marked by the BFF), which the UI app turns
 * into a page, and {@link #replay} sends a child's own refusal on exactly as it was. Any other answer passes straight through.
 */
final class RefusalCatcher extends HttpServletResponseWrapper {

    private record Header(String name, String value, boolean add) {}

    private int refusal;
    private boolean marked;
    private String contentType;
    private final List<Header> headers = new ArrayList<>();
    private final ByteArrayOutputStream body = new ByteArrayOutputStream();

    RefusalCatcher(HttpServletResponse response) {
        super(response);
    }

    /** The held-back status (401 or 403), or 0 when the answer was not a refusal. */
    int refusal() {
        return refusal;
    }

    /** True when the BFF marked the refusal as the portal's own, not a child's. */
    boolean portalRefusal() {
        return marked;
    }

    @Override
    public void setStatus(int status) {
        if (status == SC_UNAUTHORIZED || status == SC_FORBIDDEN) {
            refusal = status;
            return;
        }
        super.setStatus(status);
    }

    @Override
    public void sendError(int status) throws IOException {
        if (status == SC_UNAUTHORIZED || status == SC_FORBIDDEN) {
            refusal = status;
            return;
        }
        super.sendError(status);
    }

    @Override
    public void sendError(int status, String message) throws IOException {
        if (status == SC_UNAUTHORIZED || status == SC_FORBIDDEN) {
            refusal = status;
            return;
        }
        super.sendError(status, message);
    }

    @Override
    public void setHeader(String name, String value) {
        if (refusal == 0) {
            super.setHeader(name, value);
        } else {
            note(name, value, false);
        }
    }

    @Override
    public void addHeader(String name, String value) {
        if (refusal == 0) {
            super.addHeader(name, value);
        } else {
            note(name, value, true);
        }
    }

    private void note(String name, String value, boolean add) {
        if (name.equalsIgnoreCase(RefusalMarker.HEADER)) {
            marked = true;
        } else if (name.equalsIgnoreCase("Content-Type")) {
            contentType = value;
        } else if (!name.equalsIgnoreCase("Content-Length")) {
            headers.add(new Header(name, value, add));
        }
    }

    @Override
    public void setContentType(String type) {
        if (refusal == 0) {
            super.setContentType(type);
        } else {
            contentType = type;
        }
    }

    @Override
    public void setContentLength(int length) {
        if (refusal == 0) {
            super.setContentLength(length);
        }
    }

    @Override
    public void setContentLengthLong(long length) {
        if (refusal == 0) {
            super.setContentLengthLong(length);
        }
    }

    @Override
    public ServletOutputStream getOutputStream() throws IOException {
        return refusal == 0 ? super.getOutputStream() : new Held(body);
    }

    @Override
    public PrintWriter getWriter() throws IOException {
        return refusal == 0 ? super.getWriter() : new PrintWriter(new OutputStreamWriter(new Held(body), StandardCharsets.UTF_8), true);
    }

    @Override
    public void flushBuffer() throws IOException {
        if (refusal == 0) {
            super.flushBuffer();
        }
    }

    /** Sends the held refusal on to the browser exactly as the child gave it. */
    void replay(HttpServletResponse real) throws IOException {
        real.setStatus(refusal);
        for (Header header : headers) {
            if (header.add()) {
                real.addHeader(header.name(), header.value());
            } else {
                real.setHeader(header.name(), header.value());
            }
        }
        if (contentType != null) {
            real.setContentType(contentType);
        }
        real.getOutputStream().write(body.toByteArray());
    }

    /** Where a refused answer's body waits. */
    private static final class Held extends ServletOutputStream {
        private final ByteArrayOutputStream into;

        Held(ByteArrayOutputStream into) {
            this.into = into;
        }

        @Override
        public void write(int b) {
            into.write(b);
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setWriteListener(WriteListener listener) {
            // never async: nothing to signal
        }
    }
}
