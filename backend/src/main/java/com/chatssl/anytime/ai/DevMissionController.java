package com.chatssl.anytime.ai;

import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 로컬 시험용: 1분을 기다리지 않고 AI 대화 주제 채우기를 바로 한 번 돌린다.
 * DevCronController처럼 app.auth.dev-login=true(local 프로필)일 때만 생기고, 서버(prod)에는 없다.
 */
@Tag(name = "개발용", description = "로컬에서만 보이는 시험용 API")
@RestController
@ConditionalOnProperty(name = "app.auth.dev-login", havingValue = "true")
public class DevMissionController {

    private final MissionService missionService;

    public DevMissionController(MissionService missionService) {
        this.missionService = missionService;
    }

    @Operation(summary = "AI 대화 주제 지금 채우기 (로컬 전용)",
        description = "참여자 2명 이상인데 대화 주제가 없는 모임 채팅방을 채우고 개수를 돌려준다. AI_API_KEY가 없으면 규칙 기반으로 채운다")
    @PostMapping("/api/dev/ai/missions/run")
    public Map<String, Object> run() {
        return Map.of("filled", missionService.fillMissing());
    }
}
