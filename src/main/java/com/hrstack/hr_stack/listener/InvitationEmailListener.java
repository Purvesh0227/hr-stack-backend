package com.hrstack.hr_stack.listener;

import com.hrstack.hr_stack.event.InvitationCreatedEvent;
import com.hrstack.hr_stack.service.EmailService;
import com.hrstack.hr_stack.service.ShortLinkService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;

@Component
public class InvitationEmailListener {

    private static final Logger log = LoggerFactory.getLogger(InvitationEmailListener.class);
    private static final long HOUR_MS = 60L * 60 * 1000;

    private final EmailService emailService;
    private final ShortLinkService shortLinkService;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    public InvitationEmailListener(EmailService emailService,
                                   ShortLinkService shortLinkService) {
        this.emailService = emailService;
        this.shortLinkService = shortLinkService;
    }

    @Async("taskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onInvitationCreated(InvitationCreatedEvent event) {
        try {
            boolean employee = "EMPLOYEE".equals(event.role());

            String template = employee
                    ? "templates/email/employee-invitation.html"
                    : "templates/email/company-invitation.html";
            String path = employee ? "/register?token=" : "/set-password?token=";
            String subject = employee
                    ? "HR-Stack - You are invited to join " + event.organizationName()
                    : "HR-Stack - Set up your company account";

            String inviteUrl = buildShortInviteUrl(path, event);

            String html = emailService.loadTemplate(template)
                    .replace("{{name}}", HtmlUtils.htmlEscape(event.firstName()))
                    .replace("{{orgName}}", HtmlUtils.htmlEscape(event.organizationName()))
                    .replace("{{inviteUrl}}", HtmlUtils.htmlEscape(inviteUrl))
                    .replace("{{validFor}}", describeValidity(event.expiresOn()));

            emailService.sendHtmlEmail(event.email(), subject, html);

        } catch (RuntimeException e) {
            log.error("Invitation email failed for organization {} ({})",
                    event.organizationId(), e.getClass().getSimpleName());
        }
    }

    /**
     * Builds the full frontend invite URL, then wraps it in a short link
     * via the existing ShortLinkService so the email shows a compact URL.
     * Falls back to the full URL if the shortener fails — email delivery
     * must never be blocked by a shortener error.
     */
    private String buildShortInviteUrl(String path, InvitationCreatedEvent event) {

        String fullUrl = buildFullUrl(path, event.rawToken());

        long ttlMillis = Math.max(60_000L,
                event.expiresOn() - System.currentTimeMillis());

        try {
            return shortLinkService.createShortLink(fullUrl, ttlMillis);
        } catch (RuntimeException e) {
            log.warn("Short-link creation failed ({}); falling back to full URL.",
                    e.getClass().getSimpleName());
            return fullUrl;
        }
    }

    private String buildFullUrl(String path, String token) {
        String base = frontendUrl.endsWith("/")
                ? frontendUrl.substring(0, frontendUrl.length() - 1)
                : frontendUrl;
        return base + path + token;
    }

    private String describeValidity(long expiresOn) {
        long hours = Math.max(1, (expiresOn - System.currentTimeMillis() + HOUR_MS - 1) / HOUR_MS);
        if (hours >= 24 && hours % 24 == 0) {
            return (hours / 24) + " days";
        }
        return hours + " hours";
    }
}