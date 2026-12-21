package com.wrb.devica.common;

import java.sql.SQLTransientConnectionException;

public class ConnectionRequestLimitExceededException extends SQLTransientConnectionException {

    public ConnectionRequestLimitExceededException() {
        super("DB 커넥션 동시 요청 수가 상한에 닿았습니다.");
    }
}
