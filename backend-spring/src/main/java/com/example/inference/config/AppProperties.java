package com.example.inference.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    // Groups external integration settings away from code so the mock can be re-pointed easily.
    private Fastapi fastapi = new Fastapi();
    private Polling polling = new Polling();

    @Getter
    @Setter
    public static class Fastapi {
        private String baseUrl;
    }

    @Getter
    @Setter
    public static class Polling {
        private long intervalMillis = 3000L;
    }
}
