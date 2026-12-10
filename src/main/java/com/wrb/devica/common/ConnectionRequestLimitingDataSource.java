package com.wrb.devica.common;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DelegatingDataSource;

public class ConnectionRequestLimitingDataSource extends DelegatingDataSource {

    private final Semaphore permits;

    public ConnectionRequestLimitingDataSource(DataSource target, int maxConcurrentRequests) {
        super(target);
        this.permits = new Semaphore(maxConcurrentRequests);
    }

    @Override
    public Connection getConnection() throws SQLException {
        return limit(() -> obtainTargetDataSource().getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return limit(() -> obtainTargetDataSource().getConnection(username, password));
    }

    private Connection limit(ConnectionSupplier supplier) throws SQLException {
        if (!permits.tryAcquire()) {
            throw new ConnectionRequestLimitExceededException();
        }

        try {
            return releasingOnClose(supplier.get());
        } catch (SQLException | RuntimeException exception) {
            permits.release();
            throw exception;
        }
    }

    private Connection releasingOnClose(Connection connection) {
        AtomicBoolean released = new AtomicBoolean();
        InvocationHandler handler = (proxy, method, args) -> {
            if ("equals".equals(method.getName())) {
                return proxy == args[0];
            }

            if ("hashCode".equals(method.getName())) {
                return System.identityHashCode(proxy);
            }

            try {
                return method.invoke(connection, args);
            } catch (InvocationTargetException exception) {
                throw exception.getCause();
            } finally {
                if ("close".equals(method.getName())
                    && released.compareAndSet(false, true)) {
                    permits.release();
                }
            }
        };

        return (Connection) Proxy.newProxyInstance(
            Connection.class.getClassLoader(), new Class<?>[]{Connection.class}, handler);
    }

    @FunctionalInterface
    private interface ConnectionSupplier {

        Connection get() throws SQLException;
    }
}
