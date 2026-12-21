package com.wrb.devica.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.wrb.devica.common.ConnectionRequestLimitingDataSource;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

class DataSourceConfigTest {

    @Test
    void 상한이_0보다_크면_DataSource를_감싼다() {
        // given
        DataSource dataSource = mock(DataSource.class);

        // when
        Object result = DataSourceConfig.connectionRequestLimiter(50)
            .postProcessAfterInitialization(dataSource, "dataSource");

        // then
        assertThat(result).isInstanceOf(ConnectionRequestLimitingDataSource.class);
    }

    @Test
    void 상한이_0이면_DataSource를_그대로_둔다() {
        // given
        DataSource dataSource = mock(DataSource.class);

        // when
        Object result = DataSourceConfig.connectionRequestLimiter(0)
            .postProcessAfterInitialization(dataSource, "dataSource");

        // then
        assertThat(result).isSameAs(dataSource);
    }
}
