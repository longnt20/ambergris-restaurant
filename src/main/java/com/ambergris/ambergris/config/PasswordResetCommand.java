package com.ambergris.ambergris.config;

import com.ambergris.ambergris.service.AccountPasswordResetService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Local maintenance command. Never available through an HTTP route. */
@Component
@Profile("password-reset")
public class PasswordResetCommand implements ApplicationRunner {
    private final AccountPasswordResetService service;

    public PasswordResetCommand(AccountPasswordResetService service) {
        this.service = service;
    }

    @Override
    public void run(ApplicationArguments args) {
        String username = System.getenv("AMBERGRIS_RESET_USERNAME");
        String password = System.getenv("AMBERGRIS_RESET_PASSWORD");
        service.resetExistingActiveAccount(username, password);
        System.out.println("AMBERGRIS_PASSWORD_RESET_OK");
    }
}
