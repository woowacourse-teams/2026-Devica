package com.wrb.devica.common.config;

import com.wrb.devica.common.ConnectionRequestLimitingDataSource;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DataSourceConfig {

    @Bean
    public static BeanPostProcessor connectionRequestLimiter(
        @Value("${app.datasource.max-concurrent-connection-requests:0}") int maxConcurrentRequests
    ) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (maxConcurrentRequests > 0
                    && bean instanceof DataSource dataSource
                    && !(bean instanceof ConnectionRequestLimitingDataSource)) {
                    return new ConnectionRequestLimitingDataSource(dataSource, maxConcurrentRequests);
                }

                return bean;
            }
        };
    }
}
