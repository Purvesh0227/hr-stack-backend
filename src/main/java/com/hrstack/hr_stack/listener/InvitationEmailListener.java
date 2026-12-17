package com.hrstack.hr_stack.listener;

import com.hrstack.hr_stack.event.InvitationCreatedEvent;
import com.hrstack.hr_stack.service.EmailService;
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

    @Value("${app.frontend-url}")
    private String frontendUrl;

    public InvitationEmailListener(EmailService emailService) {
        this.emailService = emailService;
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

            String html = emailService.loadTemplate(template)
                    .replace("{{name}}", HtmlUtils.htmlEscape(event.firstName()))
                    .replace("{{orgName}}", HtmlUtils.htmlEscape(event.organizationName()))
                    .replace("{{inviteUrl}}", HtmlUtils.htmlEscape(buildUrl(path, event.rawToken())))
                    .replace("{{validFor}}", describeValidity(event.expiresOn()));

            emailService.sendHtmlEmail(event.email(), subject, html);

        } catch (RuntimeException e) {
            log.error("Invitation email failed for organization {} ({})",
                    event.organizationId(), e.getClass().getSimpleName());
        }
    }

    private String buildUrl(String path, String token) {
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