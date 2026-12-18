package com.grandazure.backend.security;

import com.grandazure.backend.service.AuthService;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods=false)
@Profile("postgres")
public class AdminBootstrap {
    @Bean ApplicationRunner initialAdmin(AuthService auth, Environment env) {
        return args -> {
            if(!"true".equals(env.getProperty("GRANDAZURE_BOOTSTRAP_ADMIN"))) return;
            auth.bootstrapAdmin(env.getProperty("GRANDAZURE_ADMIN_USERNAME"),env.getProperty("GRANDAZURE_ADMIN_NAME"),env.getProperty("GRANDAZURE_ADMIN_PASSWORD"));
        };
    }
}
