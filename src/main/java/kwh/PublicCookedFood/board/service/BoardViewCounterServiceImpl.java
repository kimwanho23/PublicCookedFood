package kwh.PublicCookedFood.board.service;

import kwh.PublicCookedFood.board.repository.BoardRepository;
import kwh.PublicCookedFood.board.repository.BoardStatsRepository;
import kwh.PublicCookedFood.common.persistence.SoftDeleteState;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 게시글 조회수를 board_stats 한 곳에서 집계한다.
 * 증가와 최초 행 생성은 upsert 한 문장으로 처리해 여러 서버의 동시 요청에도 커밋된 증가 횟수만큼 정확히 반영된다.
 */
@Service
@RequiredArgsConstructor
public class BoardViewCounterServiceImpl implements BoardViewCounterService {

    private final BoardRepository boardRepository;
    private final BoardStatsRepository boardStatsRepository;

    @Override
    @Transactional(readOnly = true)
    public long getBoardViewCount(Long boardId) {
        requireBoardId(boardId);
        return boardStatsRepository.findTotalViewsByBoardId(boardId).orElse(0L);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> getBoardViewCounts(Collection<Long> boardIds) {
        if (boardIds == null || boardIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> counts = new LinkedHashMap<>();
        for (Long boardId : boardIds) {
            if (boardId != null) {
                counts.put(boardId, 0L);
            }
        }
        if (counts.isEmpty()) {
            return Map.of();
        }
        List<BoardStatsRepository.BoardViewCountProjection> rows =
                boardStatsRepository.findViewCountsByBoardIdIn(counts.keySet());
        for (BoardStatsRepository.BoardViewCountProjection row : rows) {
            if (row.getBoardId() != null && row.getTotalViews() != null) {
                counts.put(row.getBoardId(), row.getTotalViews());
            }
        }
        return counts;
    }

    /**
     * 실패하면 예외를 그대로 전파한다. 트랜잭션 안에서 예외를 삼키면 rollback-only 상태로 커밋이 실패하므로,
     * 조회수 실패를 화면에서 무시할지는 트랜잭션 밖의 호출자가 결정한다.
     */
    @Override
    @Transactional
    public long increaseBoardViewAndGet(Long boardId) {
        requireBoardId(boardId);
        if (!boardRepository.existsByIdAndStateAndHiddenByReportFalse(boardId, SoftDeleteState.ACTIVE)) {
            return boardStatsRepository.findTotalViewsByBoardId(boardId).orElse(0L);
        }
        boardStatsRepository.upsertAddViews(boardId, 1L);
        return boardStatsRepository.findTotalViewsByBoardId(boardId).orElse(0L);
    }

    private static void requireBoardId(Long boardId) {
        if (boardId == null) {
            throw new IllegalArgumentException("게시글 ID는 필수입니다.");
        }
    }
}
