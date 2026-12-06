package kwh.PublicCookedFood.board.repository;

import kwh.PublicCookedFood.board.domain.Likes;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface LikesRepository extends JpaRepository<Likes, Long> {

    Long countByBoardId(Long boardId);

    Boolean existsByBoardIdAndAccountId(Long boardId, Long accountId);

    Optional<Likes> findByBoardIdAndAccountId(Long boardId, Long accountId);

    /**
     * 유니크 제약 충돌을 예외 없이 무시하는 원자적 삽입. 신규 삽입이면 1, 이미 있으면 0을 반환한다.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "INSERT IGNORE INTO likes (post_id, account_id) VALUES (:boardId, :accountId)", nativeQuery = true)
    int insertIfAbsent(@Param("boardId") Long boardId, @Param("accountId") Long accountId);

    /**
     * 잠금 읽기(현재 읽기). REPEATABLE READ에서 다른 트랜잭션이 방금 커밋한 행도 조회된다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Likes l WHERE l.board.id = :boardId AND l.account.id = :accountId")
    Optional<Likes> findForUpdate(@Param("boardId") Long boardId, @Param("accountId") Long accountId);
}
