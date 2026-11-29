package com.chatssl.anytime.ai;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.chatssl.anytime.domain.AiMission;
import com.chatssl.anytime.domain.Chat;
import com.chatssl.anytime.domain.ChatKind;
import com.chatssl.anytime.domain.Interest;
import com.chatssl.anytime.domain.Room;
import com.chatssl.anytime.domain.RoomMember;
import com.chatssl.anytime.domain.RoomStatus;
import com.chatssl.anytime.domain.User;
import com.chatssl.anytime.repository.ChatRepository;
import com.chatssl.anytime.repository.RoomMemberRepository;
import com.chatssl.anytime.room.RoomPhase;

/**
 * A단계: 모임 채팅방의 AI 대화 주제·미션(chats.mission)을 채운다. 모임당 한 번만 만든다.
 *
 * - 대상: 진행 예정(OPEN)인 모임 중 참여자가 2명 이상이 됐는데 아직 미션이 없는 채팅방
 * - Gemini를 쓸 수 있으면 Gemini, 키가 없거나 실패하면 규칙 기반(RuleBasedMission)으로 채운다.
 *   그래서 시연 중에 API가 막혀도 채팅방에는 항상 대화 주제가 뜬다
 * - 관심사는 참여자가 공개로 둔 것만 쓴다
 * MissionScheduler가 1분마다 부르고, 로컬에서는 POST /api/dev/ai/missions/run 으로 바로 돌릴 수 있다.
 */
@Service
public class MissionService {

    private static final Logger log = LoggerFactory.getLogger(MissionService.class);

    /** 한 번에 만드는 최대 개수 (무료 티어 분당 호출 수 보호) */
    static final int MAX_PER_RUN = 5;
    static final int MAX_INTERESTS = 20;
    static final int MAX_TEXT = 80;

    private final ChatRepository chatRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final GeminiClient gemini;

    public MissionService(ChatRepository chatRepository, RoomMemberRepository roomMemberRepository,
                          GeminiClient gemini) {
        this.chatRepository = chatRepository;
        this.roomMemberRepository = roomMemberRepository;
        this.gemini = gemini;
    }

    /** 미션이 없는 모임 채팅방을 채운다. 채운 개수 */
    @Transactional
    public int fillMissing() {
        int filled = 0;
        for (Chat chat : chatRepository.findWithoutMission(ChatKind.ROOM, RoomStatus.OPEN)) {
            if (filled >= MAX_PER_RUN) {
                break;
            }
            Room room = chat.getRoom();
            List<User> members = roomMemberRepository.findActiveWithUserByRoomId(room.getId()).stream()
                .map(RoomMember::getUser)
                .toList();
            if (members.size() < RoomPhase.MIN_MEMBERS) {
                continue;
            }
            chat.setMission(generate(room, members));
            filled++;
        }
        return filled;
    }

    /** AI 결과가 쓸 만하면 AI, 아니면 규칙 기반 */
    AiMission generate(Room room, List<User> members) {
        List<Set<String>> perMember = members.stream().map(MissionService::publicInterests).toList();
        AiMission fallback = RuleBasedMission.of(room.getActivity(), perMember);
        if (!gemini.enabled()) {
            return fallback;
        }
        try {
            AiMission ai = gemini.mission(room.getTitle(), room.getActivity(), merged(perMember));
            AiMission cleaned = clean(ai);
            if (cleaned == null) {
                log.warn("AI 대화 주제 응답이 형식에 맞지 않아 규칙 기반으로 대체 (room {})", room.getId());
                return fallback;
            }
            return cleaned;
        } catch (RuntimeException e) {
            log.warn("AI 대화 주제 생성 실패, 규칙 기반으로 대체 (room {}): {}", room.getId(), e.getMessage());
            return fallback;
        }
    }

    /** 질문 1~3개(빈 것 제외, 앞 2개만), 미션 필수. 너무 길면 자른다. 못 쓰면 null */
    static AiMission clean(AiMission ai) {
        if (ai == null || ai.questions() == null || ai.mission() == null || ai.mission().isBlank()) {
            return null;
        }
        List<String> questions = ai.questions().stream()
            .filter(q -> q != null && !q.isBlank())
            .map(q -> cut(q.trim()))
            .limit(2)
            .toList();
        if (questions.isEmpty()) {
            return null;
        }
        return new AiMission(questions, cut(ai.mission().trim()));
    }

    private static String cut(String s) {
        return s.length() > MAX_TEXT ? s.substring(0, MAX_TEXT) : s;
    }

    private static Set<String> publicInterests(User u) {
        Set<String> out = new LinkedHashSet<>();
        for (Interest i : u.getInterests()) {
            if (i.isPublic()) {
                out.add(i.getName());
            }
        }
        return out;
    }

    private static List<String> merged(List<Set<String>> perMember) {
        Set<String> all = new LinkedHashSet<>();
        perMember.forEach(all::addAll);
        return all.stream().limit(MAX_INTERESTS).toList();
    }
}
