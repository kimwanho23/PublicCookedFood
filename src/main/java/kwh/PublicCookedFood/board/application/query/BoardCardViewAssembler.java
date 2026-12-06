package kwh.PublicCookedFood.board.application.query;

import kwh.PublicCookedFood.board.application.query.view.BoardCardView;
import kwh.PublicCookedFood.board.domain.Board;
import kwh.PublicCookedFood.board.service.support.BoardStatsSummary;
import kwh.PublicCookedFood.board.service.support.BoardThumbnailExtractor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class BoardCardViewAssembler {

    public Page<BoardCardView> toPage(Page<Board> boards,
                                      Map<Long, BoardStatsSummary> boardStatsMap) {
        return toPage(boards, boardStatsMap, BoardThumbnailExtractor.ThumbnailData.empty(), Set.of());
    }

    public Page<BoardCardView> toPage(Page<Board> boards,
                                      Map<Long, BoardStatsSummary> boardStatsMap,
                                      BoardThumbnailExtractor.ThumbnailData thumbnailData,
                                      Collection<Long> featuredBoardIds) {
        return boards.map(board -> toView(board, boardStatsMap, thumbnailData, featuredBoardIds));
    }

    public List<BoardCardView> toList(List<Board> boards,
                                      Map<Long, BoardStatsSummary> boardStatsMap) {
        return toList(boards, boardStatsMap, BoardThumbnailExtractor.ThumbnailData.empty(), Set.of());
    }

    public List<BoardCardView> toList(List<Board> boards,
                                      Map<Long, BoardStatsSummary> boardStatsMap,
                                      BoardThumbnailExtractor.ThumbnailData thumbnailData,
                                      Collection<Long> featuredBoardIds) {
        if (boards == null || boards.isEmpty()) {
            return List.of();
        }
        return boards.stream()
                .map(board -> toView(board, boardStatsMap, thumbnailData, featuredBoardIds))
                .toList();
    }

    private BoardCardView toView(Board board,
                                 Map<Long, BoardStatsSummary> boardStatsMap,
                                 BoardThumbnailExtractor.ThumbnailData thumbnailData,
                                 Collection<Long> featuredBoardIds) {
        if (board == null) {
            throw new IllegalArgumentException("board must not be null");
        }
        Long boardId = board.getId();
        BoardStatsSummary stats = resolveStats(boardId, boardStatsMap);
        String thumbnailUrl = boardId == null ? null : safeThumbnailData(thumbnailData).thumbnailUrlByBoardId().get(boardId);
        boolean hasImage = boardId != null && Boolean.TRUE.equals(safeThumbnailData(thumbnailData).hasImageByBoardId().get(boardId));
        Set<Long> featuredIds = safeFeaturedIds(featuredBoardIds);
        boolean featured = boardId != null && featuredIds.contains(boardId);
        return BoardCardView.of(board, stats, thumbnailUrl, hasImage, featured);
    }

    private BoardStatsSummary resolveStats(Long boardId,
                                           Map<Long, BoardStatsSummary> boardStatsMap) {
        if (boardId == null || boardStatsMap == null) {
            return BoardStatsSummary.ZERO;
        }
        return boardStatsMap.getOrDefault(boardId, BoardStatsSummary.ZERO);
    }

    private BoardThumbnailExtractor.ThumbnailData safeThumbnailData(BoardThumbnailExtractor.ThumbnailData thumbnailData) {
        return thumbnailData == null ? BoardThumbnailExtractor.ThumbnailData.empty() : thumbnailData;
    }

    private Set<Long> safeFeaturedIds(Collection<Long> featuredBoardIds) {
        if (featuredBoardIds == null || featuredBoardIds.isEmpty()) {
            return Set.of();
        }
        if (featuredBoardIds instanceof Set<?> set) {
            @SuppressWarnings("unchecked")
            Set<Long> typedSet = (Set<Long>) set;
            return typedSet;
        }
        return Set.copyOf(featuredBoardIds);
    }
}
