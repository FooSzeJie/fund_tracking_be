package com.Jayden.personal_finance_tracking_be.auth.service;

import com.Jayden.personal_finance_tracking_be.common.exception.ServiceUnavailableException;
import com.Jayden.personal_finance_tracking_be.config.MailProperties;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class SmtpPasswordResetEmailSender implements PasswordResetEmailSender {

    private static final int SMTP_TIMEOUT_MS = 10_000;

    private final MailProperties mailProperties;

    @Override
    public void sendPasswordResetCode(
            String toEmail,
            String displayName,
            String verificationCode,
            int expiresInMinutes,
            String language
    ) {
        if (!mailProperties.isSmtpConfigured()) {
            if (mailProperties.logCodeWhenSmtpUnconfigured()) {
                log.info(
                        "[DEV EMAIL FALLBACK] SMTP (MAIL_HOST) is not configured. "
                                + "Password reset code for {} is {} (expires in {} minutes).",
                        toEmail,
                        verificationCode,
                        expiresInMinutes
                );
                return;
            }
            log.error(
                    "Password reset email could not be sent to {}: SMTP MAIL_HOST is not configured.",
                    toEmail
            );
            throw new ServiceUnavailableException(
                    "Email delivery is not configured on the server. Please contact support."
            );
        }

        JavaMailSenderImpl mailSender = buildMailSender();
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailProperties.from());
        message.setTo(toEmail);

        boolean isChinese = "zh".equalsIgnoreCase(language);
        String safeName = (displayName == null || displayName.isBlank())
                ? (isChinese ? "用户" : "there")
                : displayName.trim();

        if (isChinese) {
            message.setSubject("个人财务管理 - 重置密码验证码");
            message.setText("""
                    你好，%s：

                    我们收到了重置你「个人财务管理」账号密码的请求。
                    你的 6 位验证码为：

                    %s

                    该验证码将在 %d 分钟后失效。如果你本人没有发起此操作，请忽略此邮件，你的密码不会被更改。
                    """.formatted(safeName, verificationCode, expiresInMinutes));
        } else {
            message.setSubject("Personal Finance Tracking - Password Reset Code");
            message.setText("""
                    Hi %s,

                    We received a request to reset your Personal Finance Tracking password.
                    Your 6-digit verification code is:

                    %s

                    This code will expire in %d minutes. If you did not request a password reset, you can safely ignore this email and your password will remain unchanged.
                    """.formatted(safeName, verificationCode, expiresInMinutes));
        }

        try {
            mailSender.send(message);
            log.info("Sent password reset verification email to {}", toEmail);
        } catch (MailException ex) {
            log.error("Failed to send password reset email to {}: {}", toEmail, ex.getMessage(), ex);
            throw new ServiceUnavailableException(
                    "Unable to send verification email right now. Please try again later."
            );
        }
    }

    private JavaMailSenderImpl buildMailSender() {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(mailProperties.host());
        sender.setPort(mailProperties.port());
        sender.setDefaultEncoding(StandardCharsets.UTF_8.name());
        if (!mailProperties.username().isBlank()) {
            sender.setUsername(mailProperties.username());
            sender.setPassword(mailProperties.password());
        }

        Properties props = sender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", Boolean.toString(mailProperties.auth() && !mailProperties.username().isBlank()));
        if (mailProperties.port() == 465) {
            props.put("mail.smtp.ssl.enable", "true");
            props.put("mail.smtp.starttls.enable", "false");
        } else {
            props.put("mail.smtp.starttls.enable", Boolean.toString(mailProperties.starttls()));
            props.put("mail.smtp.starttls.required", Boolean.toString(mailProperties.starttls()));
        }
        props.put("mail.smtp.connectiontimeout", Integer.toString(SMTP_TIMEOUT_MS));
        props.put("mail.smtp.timeout", Integer.toString(SMTP_TIMEOUT_MS));
        props.put("mail.smtp.writetimeout", Integer.toString(SMTP_TIMEOUT_MS));
        return sender;
    }
}
