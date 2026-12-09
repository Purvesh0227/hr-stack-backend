package com.hrstack.hr_stack.security;

import com.hrstack.hr_stack.enums.OrganizationStatus;
import com.hrstack.hr_stack.repository.OrganizationRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Component
public class OrgStatusFilter extends OncePerRequestFilter {

    public static final String ORG_ID_ATTRIBUTE = "hrstack.organizationId";

    private static final String ALLOWED_WHEN_INACTIVE = "/organization/me";

    private final OrganizationRepository organizationRepository;

    public OrgStatusFilter(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();
        Object orgId = request.getAttribute(ORG_ID_ATTRIBUTE);

        if (authentication == null
                || !(orgId instanceof UUID organizationId)
                || isAllowedWhenInactive(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        String status = organizationRepository
                .findStatusById(organizationId)
                .orElse(null);

        if (OrganizationStatus.ACTIVE.name().equals(status)) {
            filterChain.doFilter(request, response);
            return;
        }

        // Status comes from a fixed set (DB CHECK), so it is safe in this JSON.
        String safeStatus = status == null ? "UNKNOWN" : status;
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json");
        response.getWriter().write(
                "{\"code\":\"ORG_NOT_ACTIVE\",\"status\":\"" + safeStatus
                        + "\",\"message\":\"Your organization is not active.\"}");
    }

    private boolean isAllowedWhenInactive(HttpServletRequest request) {
        return "GET".equals(request.getMethod())
                && ALLOWED_WHEN_INACTIVE.equals(request.getRequestURI());
    }
}