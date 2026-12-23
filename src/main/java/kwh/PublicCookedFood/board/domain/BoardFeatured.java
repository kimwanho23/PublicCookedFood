package kwh.PublicCookedFood.board.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import kwh.PublicCookedFood.common.BaseTimeEntity;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "board_featured")
public class BoardFeatured extends BaseTimeEntity {

    private static final int MAX_REASON_LENGTH = 255;

    @Id
    @Column(name = "board_id")
    private Long boardId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BoardFeaturedStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BoardFeaturedSource source;

    @Column(name = "featured_at", nullable = false)
    private LocalDateTime featuredAt;

    @Column(name = "unfeatured_at")
    private LocalDateTime unfeaturedAt;

    @Column(name = "selected_like_threshold")
    private Integer selectedLikeThreshold;

    @Column(name = "selected_by_account_id")
    private Long selectedByAccountId;

    @Column(length = MAX_REASON_LENGTH)
    private String reason;

    /**
     * 값 검증은 팩토리 메서드에서 끝낸다. 생성자가 예외를 던지면 SpotBugs(CT_CONSTRUCTOR_THROW)가 빌드를 막는다.
     */
    @Builder(access = AccessLevel.PRIVATE)
    private BoardFeatured(Long boardId,
                          BoardFeaturedStatus status,
                          BoardFeaturedSource source,
                          LocalDateTime featuredAt,
                          LocalDateTime unfeaturedAt,
                          Integer selectedLikeThreshold,
                          Long selectedByAccountId,
                          String reason) {
        this.boardId = boardId;
        this.status = status == null ? BoardFeaturedStatus.ACTIVE : status;
        this.source = source == null ? BoardFeaturedSource.AUTO_THRESHOLD : source;
        this.featuredAt = featuredAt == null ? LocalDateTime.now() : featuredAt;
        this.unfeaturedAt = unfeaturedAt;
        this.selectedLikeThreshold = selectedLikeThreshold;
        this.selectedByAccountId = selectedByAccountId;
        this.reason = reason;
    }

    public static BoardFeatured autoPromote(Long boardId, int threshold) {
        return BoardFeatured.builder()
                .boardId(requireBoardId(boardId))
                .status(BoardFeaturedStatus.ACTIVE)
                .source(BoardFeaturedSource.AUTO_THRESHOLD)
                .featuredAt(LocalDateTime.now())
                .selectedLikeThreshold(normalizeThreshold(threshold))
                .build();
    }

    public static BoardFeatured manualFeature(Long boardId, Long actorAccountId, String reason) {
        return BoardFeatured.builder()
                .boardId(requireBoardId(boardId))
                .status(BoardFeaturedStatus.ACTIVE)
                .source(BoardFeaturedSource.MANUAL)
                .featuredAt(LocalDateTime.now())
                .selectedByAccountId(normalizeActorId(actorAccountId))
                .reason(normalizeReason(reason))
                .build();
    }

    public boolean isActive() {
        return status == BoardFeaturedStatus.ACTIVE;
    }

    public void activateManually(Long actorAccountId, String reason) {
        this.status = BoardFeaturedStatus.ACTIVE;
        this.source = BoardFeaturedSource.MANUAL;
        this.featuredAt = LocalDateTime.now();
        this.unfeaturedAt = null;
        this.selectedLikeThreshold = null;
        this.selectedByAccountId = normalizeActorId(actorAccountId);
        this.reason = normalizeReason(reason);
    }

    public void deactivate(String reason) {
        if (!isActive()) {
            return;
        }
        this.status = BoardFeaturedStatus.INACTIVE;
        this.unfeaturedAt = LocalDateTime.now();
        this.reason = normalizeReason(reason);
    }

    private static Long requireBoardId(Long boardId) {
        if (boardId == null || boardId <= 0L) {
            throw new IllegalArgumentException("boardId must be positive");
        }
        return boardId;
    }

    private static Integer normalizeThreshold(Integer threshold) {
        if (threshold == null) {
            return null;
        }
        if (threshold <= 0) {
            throw new IllegalArgumentException("selectedLikeThreshold must be positive");
        }
        return threshold;
    }

    private static Long normalizeActorId(Long actorAccountId) {
        if (actorAccountId == null) {
            return null;
        }
        if (actorAccountId <= 0L) {
            throw new IllegalArgumentException("selectedByAccountId must be positive");
        }
        return actorAccountId;
    }

    private static String normalizeReason(String reason) {
        if (reason == null) {
            return null;
        }
        String trimmed = reason.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= MAX_REASON_LENGTH
                ? trimmed
                : trimmed.substring(0, MAX_REASON_LENGTH);
    }
}
