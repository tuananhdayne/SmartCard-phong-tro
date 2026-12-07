package com.example.QLPT.TheThongMinh.BaoMat;

import com.example.QLPT.Enity.Enum.Enum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * ddl-auto=update không sửa ràng buộc CHECK của cột enum đã có => thêm giá trị enum mới (VD: GATE_OPEN "Mở cổng")
 * sẽ bị DB từ chối. Mỗi lần khởi động: dựng lại ràng buộc theo đúng enum hiện tại.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CardSchemaUpgrade implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        String values = Arrays.stream(Enum.CardAccessAction.values()).map(v -> "'" + v.name() + "'").collect(Collectors.joining(","));
        try {
            jdbc.execute("ALTER TABLE card_access_logs DROP CONSTRAINT IF EXISTS card_access_logs_action_check");
            jdbc.execute("ALTER TABLE card_access_logs ADD CONSTRAINT card_access_logs_action_check CHECK (action IN (" + values + "))");
        } catch (Exception e) {
            log.warn("Không cập nhật được ràng buộc card_access_logs.action: {}", e.getMessage());
        }
    }
}
