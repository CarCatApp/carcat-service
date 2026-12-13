package com.carland.carland_service.service;

import com.carland.carland_service.entity.ReminderNoticeSend;
import com.carland.carland_service.repository.ReminderNoticeSendRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * tr: Müştəri və ya partner faiz sətirini dəyişəndə köhnə «getdi / atlandı» yazısı silinir.
 *     Növbəti iş çubuğu yenidən ölçür.
 * en: A customer or partner edit of a percentage drops the old sent or skipped row.
 *     The next run measures the bar again.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReminderNoticeLedger {

    private final ReminderNoticeSendRepository sendRepository;

    @Transactional
    public void forgetMaintenance(Long percentageId) {
        if (percentageId == null) {
            return;
        }
        int removed = sendRepository.deleteByPercentageIdAndKindIn(
                percentageId,
                List.of(ReminderNoticeSend.KIND_SOON, ReminderNoticeSend.KIND_DUE));
        if (removed > 0) {
            log.info("reminder ledger cleared percentageId={} rows={}", percentageId, removed);
        }
    }
}
