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
            String html = emailService
                    .loadTemplate("templates/email/company-invitation.html")
                    .replace("{{name}}", HtmlUtils.htmlEscape(event.firstName()))
                    .replace("{{orgName}}", HtmlUtils.htmlEscape(event.organizationName()))
                    .replace("{{inviteUrl}}", HtmlUtils.htmlEscape(buildInviteUrl(event.rawToken())))
                    .replace("{{validFor}}", describeValidity(event.expiresOn()));

            emailService.sendHtmlEmail(
                    event.email(),
                    "HR-Stack - Set up your company account",
                    html);

        } catch (RuntimeException e) {
            // Company is already saved; the system admin can send a new invite later.
            // Not logged: email address, token, stack trace (may contain provider text).
            log.error("Invitation email failed for organization {} ({})",
                    event.organizationId(), e.getClass().getSimpleName());
        }
    }

    private String buildInviteUrl(String token) {
        String base = frontendUrl.endsWith("/")
                ? frontendUrl.substring(0, frontendUrl.length() - 1)
                : frontendUrl;
        return base + "/set-password?token=" + token;
    }

    private String describeValidity(long expiresOn) {
        long hours = Math.max(1, (expiresOn - System.currentTimeMillis() + HOUR_MS - 1) / HOUR_MS);
        if (hours >= 24 && hours % 24 == 0) {
            return (hours / 24) + " days";
        }
        return hours + " hours";
    }
}