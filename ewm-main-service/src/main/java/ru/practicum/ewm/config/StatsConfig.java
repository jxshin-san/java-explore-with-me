    package ru.practicum.ewm.config;

    import org.springframework.beans.factory.annotation.Value;
    import org.springframework.context.annotation.Bean;
    import org.springframework.context.annotation.Configuration;
    import org.springframework.web.client.RestTemplate;
    import ru.practicum.ewm.stats.client.HttpStatsClient;
    import ru.practicum.ewm.stats.client.StatsClient;

    @Configuration
    public class StatsConfig {
        @Bean
        public RestTemplate restTemplate() {
            return new RestTemplate();
        }

        @Bean
        public StatsClient statsClient(RestTemplate restTemplate, @Value("${stats-server.url}") String url) {
            return new HttpStatsClient(restTemplate, url);
        }
    }
