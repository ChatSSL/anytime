package com.chatssl.anytime.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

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

class MissionServiceTest {

    private final ChatRepository chats = mock(ChatRepository.class);
    private final RoomMemberRepository roomMembers = mock(RoomMemberRepository.class);
    private final GeminiClient gemini = mock(GeminiClient.class);
    private final MissionService service = new MissionService(chats, roomMembers, gemini);

    @Test
    void 키가_없으면_규칙_기반으로_채운다() {
        User a = user(1L, new Interest("보드게임 카탄", true));
        User b = user(2L, new Interest("할리갈리", true));
        Chat chat = roomChat(10L, a, "보드게임");
        when(chats.findWithoutMission(ChatKind.ROOM, RoomStatus.OPEN)).thenReturn(List.of(chat));
        when(roomMembers.findActiveWithUserByRoomId(10L))
            .thenReturn(List.of(new RoomMember(chat.getRoom(), a), new RoomMember(chat.getRoom(), b)));
        when(gemini.enabled()).thenReturn(false);

        assertThat(service.fillMissing()).isEqualTo(1);

        assertThat(chat.getMission().mission()).isEqualTo("서로 이름 대신 닉네임 유래 맞히기");
        verify(gemini, never()).mission(anyString(), anyString(), anyList());
    }

    @Test
    void 참여자가_한_명이면_만들지_않는다() {
        User a = user(1L);
        Chat chat = roomChat(10L, a, "식사");
        when(chats.findWithoutMission(ChatKind.ROOM, RoomStatus.OPEN)).thenReturn(List.of(chat));
        when(roomMembers.findActiveWithUserByRoomId(10L)).thenReturn(List.of(new RoomMember(chat.getRoom(), a)));

        assertThat(service.fillMissing()).isZero();
        assertThat(chat.getMission()).isNull();
    }

    @Test
    void AI에는_공개한_관심사만_보낸다() {
        User a = user(1L, new Interest("산책", true), new Interest("비공개취미", false));
        User b = user(2L, new Interest("러닝", true));
        Chat chat = roomChat(10L, a, "산책");
        when(chats.findWithoutMission(ChatKind.ROOM, RoomStatus.OPEN)).thenReturn(List.of(chat));
        when(roomMembers.findActiveWithUserByRoomId(10L))
            .thenReturn(List.of(new RoomMember(chat.getRoom(), a), new RoomMember(chat.getRoom(), b)));
        when(gemini.enabled()).thenReturn(true);
        AiMission ai = new AiMission(List.of("질문1", "질문2", "질문3"), "미션");
        when(gemini.mission(anyString(), anyString(), anyList())).thenReturn(ai);

        service.fillMissing();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> sent = ArgumentCaptor.forClass(List.class);
        verify(gemini).mission(eq("모임 10"), eq("산책"), sent.capture());
        assertThat(sent.getValue()).containsExactlyInAnyOrder("산책", "러닝");
        // 질문은 앞 2개만 쓴다
        assertThat(chat.getMission().questions()).containsExactly("질문1", "질문2");
        assertThat(chat.getMission().mission()).isEqualTo("미션");
    }

    @Test
    void AI가_실패하면_규칙_기반으로_대신한다() {
        User a = user(1L, new Interest("점심 맛집", true));
        User b = user(2L, new Interest("밥", true));
        Chat chat = roomChat(10L, a, "식사");
        when(chats.findWithoutMission(ChatKind.ROOM, RoomStatus.OPEN)).thenReturn(List.of(chat));
        when(roomMembers.findActiveWithUserByRoomId(10L))
            .thenReturn(List.of(new RoomMember(chat.getRoom(), a), new RoomMember(chat.getRoom(), b)));
        when(gemini.enabled()).thenReturn(true);
        when(gemini.mission(anyString(), anyString(), anyList())).thenThrow(new IllegalStateException("429"));

        service.fillMissing();

        assertThat(chat.getMission().mission()).isEqualTo("서로 다른 메뉴를 시켜 한 입씩 나눠 먹기");
    }

    @Test
    void 형식이_이상한_AI_응답은_버린다() {
        assertThat(MissionService.clean(null)).isNull();
        assertThat(MissionService.clean(new AiMission(List.of(" ", ""), "미션"))).isNull();
        assertThat(MissionService.clean(new AiMission(List.of("질문"), " "))).isNull();
        assertThat(MissionService.clean(new AiMission(List.of("질문"), "미션")).questions()).containsExactly("질문");
    }

    @Test
    void 공통_개념이_없으면_활동으로_고른다() {
        AiMission m = RuleBasedMission.of("코딩", List.of(List.of("영화"), List.of("음악")));
        assertThat(m.mission()).isEqualTo("각자 요즘 막힌 문제를 한 문장으로 설명하기");

        AiMission unknown = RuleBasedMission.of("뜨개질", List.<List<String>>of(List.of(), List.of()));
        assertThat(unknown.questions().get(0)).isEqualTo("뜨개질에서 제일 기대되는 건 뭐예요?");
    }

    private static User user(Long id, Interest... interests) {
        User u = new User("hash-" + id, "SEED:u" + id + "@dankook.ac.kr", "단국대학교", "유저" + id);
        u.setId(id);
        u.setManner(new BigDecimal("36.5"));
        for (Interest i : interests) {
            u.getInterests().add(i);
        }
        return u;
    }

    private static Chat roomChat(Long roomId, User host, String activity) {
        Room room = new Room(host, "모임 " + roomId, activity, 2, 720, 780,
            LocalDate.of(2026, 12, 2), "학생회관", 4, null);
        room.setId(roomId);
        Chat chat = Chat.forRoom(room);
        chat.setId(roomId * 10);
        return chat;
    }
}
