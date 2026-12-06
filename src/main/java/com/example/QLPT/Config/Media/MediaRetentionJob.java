package com.example.QLPT.Config.Media;

import com.example.QLPT.Enity.SmartCard;
import com.example.QLPT.Repository.CardAccessLogRepository;
import com.example.QLPT.Repository.SmartCardRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * DỌN DỮ LIỆU HẾT HẠN (chạy 3h sáng mỗi ngày)
 *  - Ảnh thẻ không được cập nhật quá app.media.retention-days (mặc định 730 ngày ~ 2 năm) => xóa file,
 *    API ảnh trả 204 (rỗng) => app hiển thị placeholder.
 *  - Nhật ký quẹt thẻ cũ hơn app.card.log-retention-days bị xóa để bảng không phình vô hạn.
 * Đặt @EnableScheduling ở đây để không phải sửa QlptApplication.
 */
@Configuration
@EnableScheduling
@RequiredArgsConstructor
public class MediaRetentionJob {

    private static final Logger LOG = LoggerFactory.getLogger(MediaRetentionJob.class);

    private final SmartCardRepository cardRepository;
    private final CardAccessLogRepository accessLogRepository;
    private final MediaStorageService storage;

    @Value("${app.media.retention-days:730}")
    private int mediaRetentionDays;

    @Value("${app.card.log-retention-days:730}")
    private int logRetentionDays;

    @Scheduled(cron = "${app.media.retention-cron:0 0 3 * * *}")
    @Transactional
    public void purgeExpired() {
        LocalDateTime now = LocalDateTime.now();
        List<SmartCard> expired = cardRepository.findByPhotoPathIsNotNullAndPhotoUpdatedAtBefore(now.minusDays(mediaRetentionDays));
        for (SmartCard c : expired) {
            storage.delete(c.getPhotoPath());
            c.setPhotoPath(null);
            c.setPhotoPurgedAt(now);
        }
        int logs = accessLogRepository.deleteOlderThan(now.minusDays(logRetentionDays));
        if (!expired.isEmpty() || logs > 0) {
            LOG.info("[Retention] Đã xóa {} ảnh thẻ hết hạn, {} nhật ký quẹt thẻ cũ", expired.size(), logs);
        }
    }
}
