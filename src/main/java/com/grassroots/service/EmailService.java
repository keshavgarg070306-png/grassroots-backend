package com.grassroots.service;

import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class EmailService {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String fromEmail;

    @Async
    public void sendOtpEmail(String toEmail, String otp, String userName) {
        log.info("\n===================================================\n" +
                 " [REAL-AUTH OTP DISPATCH] -> {}\n" +
                 " USER: {}\n" +
                 " 6-DIGIT VERIFICATION CODE: {}\n" +
                 " EXPIRES IN: 5 MINUTES\n" +
                 "===================================================\n",
                 toEmail, userName, otp);

        if (mailSender != null && fromEmail != null && !fromEmail.isBlank()) {
            try {
                MimeMessage message = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
                helper.setFrom(fromEmail, "Grassroots Radar Security");
                helper.setTo(toEmail);
                helper.setSubject("Grassroots Radar — Your 6-Digit Verification Code");

                String htmlContent = buildEmailTemplate(userName, otp);
                helper.setText(htmlContent, true);

                mailSender.send(message);
                log.info("Successfully dispatched real verification email to {}", toEmail);
            } catch (Exception e) {
                log.warn("Could not dispatch SMTP email to {} (falling back to console OTP): {}", toEmail, e.getMessage());
            }
        }
    }

    private String buildEmailTemplate(String userName, String otp) {
        return "<!DOCTYPE html>" +
               "<html>" +
               "<head><style>" +
               "body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; background: #0a0a0c; color: #ffffff; padding: 24px; }" +
               ".card { background: #121216; border: 1px solid #22222a; border-radius: 12px; padding: 32px; max-width: 480px; margin: 0 auto; }" +
               ".logo { font-size: 20px; font-weight: 800; color: #00ff88; letter-spacing: 2px; text-transform: uppercase; margin-bottom: 24px; }" +
               ".otp-box { background: #00ff8815; border: 1px dashed #00ff88; border-radius: 8px; font-size: 32px; font-weight: 800; letter-spacing: 8px; color: #00ff88; text-align: center; padding: 16px; margin: 24px 0; font-family: monospace; }" +
               ".footer { font-size: 12px; color: #777788; margin-top: 24px; text-align: center; }" +
               "</style></head>" +
               "<body>" +
               "<div class='card'>" +
               "<div class='logo'>GR RADAR // IDENTITY VERIFICATION</div>" +
               "<p>Hello <strong>" + (userName != null ? userName : "Athlete/Scout") + "</strong>,</p>" +
               "<p>Welcome to <strong>Grassroots Radar</strong>. Please use the one-time verification code below to verify your email address and activate your account:</p>" +
               "<div class='otp-box'>" + otp + "</div>" +
               "<p style='color: #a0a0b0; font-size: 13px;'>This code is valid for <strong>5 minutes</strong>. If you did not create this account, please ignore this email.</p>" +
               "<div class='footer'>Grassroots Radar Security &copy; 2026. Precision Scouting & Performance Analytics.</div>" +
               "</div>" +
               "</body>" +
               "</html>";
    }
}
