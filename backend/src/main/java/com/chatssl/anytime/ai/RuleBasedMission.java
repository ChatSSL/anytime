package com.chatssl.anytime.ai;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.chatssl.anytime.domain.AiMission;
import com.chatssl.anytime.recommend.InterestConcepts;

/**
 * AI를 못 쓸 때(키 없음, 호출 실패, 이상한 응답) 쓰는 규칙 기반 대화 주제·미션.
 * 프론트 src/lib/ai.ts의 icebreaker()를 옮겼다. 참여자 모두가 가진 관심사 개념이 있으면 그걸로, 없으면 활동으로 고른다.
 */
final class RuleBasedMission {

    private record Pick(List<String> questions, String mission) {
    }

    private static final Map<String, Pick> BANK = Map.of(
        "보드게임", new Pick(List.of("최근 가장 재밌게 한 보드게임은?", "이기고 싶은 편이에요, 즐기고 싶은 편이에요?"),
            "서로 이름 대신 닉네임 유래 맞히기"),
        "카페공부", new Pick(List.of("요즘 가장 집중이 잘 되는 장소는 어디예요?", "공부할 때 꼭 필요한 음료는요?"),
            "오늘 끝낼 한 가지를 서로 말하고 마지막에 확인하기"),
        "산책", new Pick(List.of("캠퍼스에서 제일 좋아하는 장소는요?", "걸으면서 듣기 좋은 노래 하나만 추천해 주세요."),
            "10분 동안 안 가본 길로만 걸어보기"),
        "식사", new Pick(List.of("학식 중에 최애 메뉴는요?", "이번 학기 가장 잘한 선택은 뭐예요?"),
            "서로 다른 메뉴를 시켜 한 입씩 나눠 먹기"),
        "코딩", new Pick(List.of("요즘 가장 재밌게 본 개발 이야기가 있나요?", "처음 코드를 짰을 때 기억나세요?"),
            "각자 요즘 막힌 문제를 한 문장으로 설명하기")
    );

    private RuleBasedMission() {
    }

    /**
     * @param activity 모임 활동 (공통 개념이 없을 때 주제)
     * @param memberInterests 참여자별 관심사 목록
     */
    static AiMission of(String activity, List<? extends Collection<String>> memberInterests) {
        String topic = sharedConcepts(memberInterests).stream().findFirst().orElse(activity);
        Pick pick = BANK.get(topic);
        if (pick == null) {
            return new AiMission(
                List.of(activity + "에서 제일 기대되는 건 뭐예요?", "이번 학기 가장 기억에 남는 순간은요?"),
                "서로 공통점 세 가지 찾기");
        }
        return new AiMission(pick.questions(), pick.mission());
    }

    /** 모든 참여자가 가진 개념. 첫 참여자의 순서대로 */
    static Set<String> sharedConcepts(List<? extends Collection<String>> memberInterests) {
        if (memberInterests.isEmpty()) {
            return Set.of();
        }
        Set<String> shared = new LinkedHashSet<>(InterestConcepts.concepts(memberInterests.get(0)));
        for (Collection<String> interests : memberInterests.subList(1, memberInterests.size())) {
            shared.retainAll(InterestConcepts.concepts(interests));
        }
        return shared;
    }
}
