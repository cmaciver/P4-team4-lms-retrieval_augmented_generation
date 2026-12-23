package com.syskan.lms.content.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Makes the team gateway's route work. The gateway turns /api/content/x into /content/x
 * (StripPrefix=1); this maps /content/x (and /content/v1/x, /content/api/v1/x) onto /api/v1/x,
 * before security runs, so the same rules apply either way. Same as course-catalog-service.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class GatewayPathFilter extends OncePerRequestFilter {

    private static final Pattern GATEWAY = Pattern.compile("/content(?:/api)?(?:/v1)?(/.*)?");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Matcher matcher = GATEWAY.matcher(request.getRequestURI().substring(request.getContextPath().length()));
        if (!matcher.matches()) {
            chain.doFilter(request, response);
            return;
        }
        String rest = matcher.group(1) == null ? "" : matcher.group(1);
        chain.doFilter(new Rewritten(request, "/api/v1" + rest), response);
    }

    private static final class Rewritten extends HttpServletRequestWrapper {

        private final String path;

        Rewritten(HttpServletRequest request, String path) {
            super(request);
            this.path = path;
        }

        @Override
        public String getRequestURI() {
            return getContextPath() + path;
        }

        @Override
        public String getServletPath() {
            return path;
        }

        @Override
        public String getPathInfo() {
            return null;
        }

        @Override
        public StringBuffer getRequestURL() {
            return new StringBuffer(getScheme() + "://" + getServerName() + ":" + getServerPort() + getRequestURI());
        }
    }
}
