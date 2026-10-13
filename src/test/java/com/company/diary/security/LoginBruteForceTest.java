package com.company.diary.security;

import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.security.AuthenticationManagerSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class LoginBruteForceTest {

    static final String USER = "bruteforce-u";

    @Autowired
    AuthenticationManagerSupplier authenticationManagerSupplier;
    @Autowired
    DiaryTestUsers users;

    @BeforeEach
    void setUp() {
        users.create(USER, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.7");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
        users.removeAll(USER);
    }

    @Test
    void fiveWrongPasswordsBlockLogin() {
        AuthenticationManager manager = authenticationManagerSupplier.getAuthenticationManager();
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> manager.authenticate(new UsernamePasswordAuthenticationToken(USER, "wrong")))
                    .isInstanceOf(BadCredentialsException.class);
        }
        assertThatThrownBy(() -> manager.authenticate(
                new UsernamePasswordAuthenticationToken(USER, "pass")))
                .isInstanceOf(LockedException.class);
    }
}
