package com.backfill.web;

import com.backfill.common.ApiException;
import com.backfill.common.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

/** Stops reading a request body after 64 KB. Tomcat has no such limit for JSON. */
@Component
class RequestSizeFilter extends OncePerRequestFilter {

    private static final int MAX_BYTES = 64 * 1024;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        chain.doFilter(new ContentCachingRequestWrapper(request, MAX_BYTES) {
            @Override
            protected void handleContentOverflow(int limit) {
                throw new ApiException(ErrorCode.PAYLOAD_TOO_LARGE, "The request body is too large");
            }
        }, response);
    }
}
