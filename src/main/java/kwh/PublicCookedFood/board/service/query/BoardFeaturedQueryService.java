package kwh.PublicCookedFood.board.service.query;

import kwh.PublicCookedFood.board.domain.Board;
import kwh.PublicCookedFood.board.domain.BoardFeaturedStatus;
import kwh.PublicCookedFood.board.repository.BoardFeaturedRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BoardFeaturedQueryService {

    private final BoardFeaturedRepository boardFeaturedRepository;

    @Transactional(readOnly = true)
    public Set<Long> resolveActiveBoardIds(Collection<Board> boards) {
        if (boards == null || boards.isEmpty()) {
            return Set.of();
        }
        List<Long> boardIds = boards.stream()
                .map(Board::getId)
                .filter(id -> id != null && id > 0L)
                .toList();
        if (boardIds.isEmpty()) {
            return Set.of();
        }
        return boardFeaturedRepository.findBoardIdsByBoardIdInAndStatus(boardIds, BoardFeaturedStatus.ACTIVE)
                .stream()
                .collect(Collectors.toUnmodifiableSet());
    }
}
