package com.wrb.devica.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

class ConnectionRequestLimitingDataSourceTest {

    @Test
    void 상한만큼_커넥션을_쥐고_있으면_다음_요청은_기다리지_않고_실패한다() throws SQLException {
        // given
        DataSource target = mock(DataSource.class);
        given(target.getConnection()).willAnswer(invocation -> mock(Connection.class));
        ConnectionRequestLimitingDataSource dataSource = new ConnectionRequestLimitingDataSource(target, 1);
        dataSource.getConnection();

        // when & then
        assertThatThrownBy(dataSource::getConnection)
            .isInstanceOf(ConnectionRequestLimitExceededException.class);
    }

    @Test
    void 커넥션을_반납하면_다시_요청할_수_있다() throws SQLException {
        // given
        DataSource target = mock(DataSource.class);
        given(target.getConnection()).willAnswer(invocation -> mock(Connection.class));
        ConnectionRequestLimitingDataSource dataSource = new ConnectionRequestLimitingDataSource(target, 1);
        Connection connection = dataSource.getConnection();

        // when
        connection.close();
        connection.close();

        // then
        assertThatCode(dataSource::getConnection).doesNotThrowAnyException();
        assertThatThrownBy(dataSource::getConnection)
            .isInstanceOf(ConnectionRequestLimitExceededException.class);
    }

    @Test
    void 커넥션을_얻지_못하면_상한을_차지하지_않는다() throws SQLException {
        // given
        DataSource target = mock(DataSource.class);
        given(target.getConnection())
            .willThrow(new SQLTransientConnectionException("커넥션 대기 시간 초과"))
            .willAnswer(invocation -> mock(Connection.class));
        ConnectionRequestLimitingDataSource dataSource = new ConnectionRequestLimitingDataSource(target, 1);

        // when
        assertThatThrownBy(dataSource::getConnection)
            .hasMessage("커넥션 대기 시간 초과");

        // then
        assertThatCode(dataSource::getConnection).doesNotThrowAnyException();
    }

    @Test
    void close가_아닌_호출은_원래_커넥션에_넘긴다() throws SQLException {
        // given
        Connection target = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        given(target.prepareStatement("select 1")).willReturn(statement);
        ConnectionRequestLimitingDataSource dataSource = limitingDataSourceOf(target, 1);

        // when
        PreparedStatement result = dataSource.getConnection().prepareStatement("select 1");

        // then
        assertThat(result).isSameAs(statement);
    }

    @Test
    void 원래_커넥션이_던진_예외를_감싸지_않고_그대로_던진다() throws SQLException {
        // given
        Connection target = mock(Connection.class);
        SQLException failure = new SQLException("쿼리 실패");
        given(target.prepareStatement("select 1")).willThrow(failure);
        Connection connection = limitingDataSourceOf(target, 1).getConnection();

        // when & then
        assertThatThrownBy(() -> connection.prepareStatement("select 1"))
            .isSameAs(failure);
    }

    @Test
    void close가_실패해도_상한을_돌려준다() throws SQLException {
        // given
        Connection target = mock(Connection.class);
        willThrow(new SQLException("반납 실패")).given(target).close();
        ConnectionRequestLimitingDataSource dataSource = limitingDataSourceOf(target, 1);
        Connection connection = dataSource.getConnection();

        // when
        assertThatThrownBy(connection::close)
            .hasMessage("반납 실패");

        // then
        assertThatCode(dataSource::getConnection).doesNotThrowAnyException();
    }

    @Test
    void 감싼_커넥션은_자기_자신과만_같다() throws SQLException {
        // given
        Connection target = mock(Connection.class);
        Connection connection = limitingDataSourceOf(target, 1).getConnection();

        // when & then
        assertThat(connection).isEqualTo(connection).isNotEqualTo(target);
        assertThat(connection.hashCode()).isEqualTo(System.identityHashCode(connection));
    }

    private ConnectionRequestLimitingDataSource limitingDataSourceOf(Connection connection, int maxConcurrentRequests)
        throws SQLException {
        DataSource target = mock(DataSource.class);
        given(target.getConnection()).willReturn(connection);
        return new ConnectionRequestLimitingDataSource(target, maxConcurrentRequests);
    }
}
