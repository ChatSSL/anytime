package com.chatssl.anytime.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.chatssl.anytime.domain.Chat;
import com.chatssl.anytime.domain.ChatKind;
import com.chatssl.anytime.domain.RoomStatus;

public interface ChatRepository extends JpaRepository<Chat, Long> {

    Optional<Chat> findByRoomId(Long roomId);

    @Query("select c from Chat c left join fetch c.room where c.id = :id")
    Optional<Chat> findWithRoomById(@Param("id") Long id);

    /** A단계: 아직 AI 대화 주제가 없는 모임 채팅방 (모임 상태가 status인 것). 오래된 방부터 */
    @Query("select c from Chat c join fetch c.room r where c.kind = :kind and c.mission is null and r.status = :status order by c.id")
    List<Chat> findWithoutMission(@Param("kind") ChatKind kind, @Param("status") RoomStatus status);
}
