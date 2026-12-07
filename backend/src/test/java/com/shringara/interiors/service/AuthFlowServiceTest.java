package com.shringara.interiors.service;

import com.shringara.interiors.dto.EmailRequest;
import com.shringara.interiors.dto.OtpRequest;
import com.shringara.interiors.dto.RegisterRequest;
import com.shringara.interiors.entity.*;
import com.shringara.interiors.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthFlowServiceTest {
    private UserRepository users;
    private AuthChallengeRepository challenges;
    private JwtTokenRepository jwtTokens;
    private MailSender mail;
    private BCryptPasswordEncoder encoder;
    private AuthFlowService service;
    @BeforeEach void setup() {
        users=mock(UserRepository.class); challenges=mock(AuthChallengeRepository.class); jwtTokens=mock(JwtTokenRepository.class); mail=mock(MailSender.class);
        encoder=new BCryptPasswordEncoder(4); service=new AuthFlowService(users,challenges,jwtTokens,encoder,mail);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"from","no-reply@example.test");
    }
    @Test void registrationCreatesInactiveUserAndEmailsHashedOtp() {
        when(users.existsByEmailIgnoreCase(any())).thenReturn(false); when(users.existsByUsernameIgnoreCase(any())).thenReturn(false);
        when(users.save(any(User.class))).thenAnswer(i->i.getArgument(0));
        var result=service.register(new RegisterRequest("buyer","buyer@example.test","long-enough-password"));
        assertEquals("Verification code sent to your email.",result.message());
        var challenge=org.mockito.ArgumentCaptor.forClass(AuthChallenge.class);
        verify(challenges).save(challenge.capture());
        assertEquals(AuthChallenge.Purpose.EMAIL_VERIFICATION,challenge.getValue().getPurpose());
        assertTrue(encoder.matches(extractCodeFromMail(),challenge.getValue().getTokenHash()));
    }
    @Test void unknownForgotRequestIsGenericAndSendsNothing() {
        when(users.findByEmailIgnoreCase("missing@example.test")).thenReturn(Optional.empty());
        assertEquals("If an account exists for this email, a verification code has been sent.",service.forgot(new EmailRequest("missing@example.test")));
        verify(mail,never()).send(any(SimpleMailMessage.class));
    }
    @Test void activeAccountForgotRequestSendsPasswordResetOtp() {
        User user=new User("buyer","buyer@example.test",encoder.encode("long-enough-password"));
        user.setAccountStatus(AccountStatus.ACTIVE);
        when(users.findByEmailIgnoreCase("buyer@example.test")).thenReturn(Optional.of(user));
        assertEquals("If an account exists for this email, a verification code has been sent.",service.forgot(new EmailRequest("buyer@example.test")));
        var challenge=org.mockito.ArgumentCaptor.forClass(AuthChallenge.class);
        verify(challenges).save(challenge.capture());
        assertEquals(AuthChallenge.Purpose.PASSWORD_RESET,challenge.getValue().getPurpose());
        var message=org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(message.capture());
        assertEquals("buyer@example.test",message.getValue().getTo()[0]);
        assertTrue(message.getValue().getSubject().contains("Reset"));
        assertTrue(message.getValue().getText().contains("verification code"));
    }
    @Test void emailVerificationActivatesAccountAndConsumesCode() {
        User user=new User("buyer","buyer@example.test",encoder.encode("long-enough-password"));
        user.setAccountStatus(AccountStatus.INACTIVE);
        AuthChallenge challenge=new AuthChallenge(user,encoder.encode("123456"),AuthChallenge.Purpose.EMAIL_VERIFICATION,java.time.Instant.now().plusSeconds(600));
        when(users.findByEmailIgnoreCase("buyer@example.test")).thenReturn(Optional.of(user));
        when(challenges.findFirstByUser_IdAndPurposeAndUsedAtIsNullOrderByCreatedAtDesc(null,AuthChallenge.Purpose.EMAIL_VERIFICATION)).thenReturn(Optional.of(challenge));
        assertEquals("Email verified successfully. Please log in.",service.verifyEmail(new OtpRequest("buyer@example.test","123456")));
        assertEquals(AccountStatus.ACTIVE,user.getAccountStatus()); assertNotNull(challenge.getUsedAt());
    }
    private String extractCodeFromMail() {
        var captor=org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(captor.capture());
        return captor.getValue().getText().split("Your verification code is:\\n")[1].substring(0,6);
    }
}
