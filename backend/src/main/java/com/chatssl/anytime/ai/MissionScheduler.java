package com.chatssl.anytime.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * A단계: 1분마다 미션이 없는 모임 채팅방을 채운다.
 * 18단계 크론과 같은 스위치(app.cron.enabled, 환경 변수 CRON_ENABLED)로 켜고 끈다.
 */
@Component
@ConditionalOnProperty(name = "app.cron.enabled", havingValue = "true", matchIfMissing = true)
public class MissionScheduler {

    private static final Logger log = LoggerFactory.getLogger(MissionScheduler.class);

    private final MissionService missionService;

    public MissionScheduler(MissionService missionService) {
        this.missionService = missionService;
    }

    @Scheduled(initialDelay = 30_000, fixedDelay = 60_000)
    public void run() {
        try {
            int filled = missionService.fillMissing();
            if (filled > 0) {
                log.info("AI 대화 주제 {}개 생성", filled);
            }
        } catch (RuntimeException e) {
            log.warn("AI 대화 주제 작업 실패: {}", e.getMessage());
        }
    }
}
