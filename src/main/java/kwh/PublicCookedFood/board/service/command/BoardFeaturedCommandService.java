package kwh.PublicCookedFood.board.service.command;

import kwh.PublicCookedFood.board.domain.BoardFeatured;
import kwh.PublicCookedFood.board.repository.BoardFeaturedRepository;
import kwh.PublicCookedFood.board.repository.BoardRepository;
import kwh.PublicCookedFood.board.service.query.BoardPolicyQueryService;
import kwh.PublicCookedFood.common.persistence.SoftDeleteState;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BoardFeaturedCommandService {

    private static final String REPORT_HIDDEN_REASON = "AUTO_HIDDEN_BY_REPORT";
    private static final String DELETED_REASON = "BOARD_DELETED";
    private static final String MANUAL_UNFEATURE_REASON = "MANUAL_UNFEATURE";

    private final BoardFeaturedRepository boardFeaturedRepository;
    private final BoardRepository boardRepository;
    private final BoardPolicyQueryService boardPolicyQueryService;

    @Transactional
    public void syncAutoPromotion(long boardId, long likeCount) {
        int threshold = boardPolicyQueryService.getFeaturedLikeThreshold();
        if (likeCount < threshold) {
            return;
        }
        if (!boardRepository.existsByIdAndStateAndHiddenByReportFalse(boardId, SoftDeleteState.ACTIVE)) {
            return;
        }
        if (boardFeaturedRepository.findById(boardId).isPresent()) {
            return;
        }
        boardFeaturedRepository.save(BoardFeatured.autoPromote(boardId, threshold));
    }

    @Transactional
    public void deactivateForHiddenBoard(long boardId) {
        deactivate(boardId, REPORT_HIDDEN_REASON);
    }

    @Transactional
    public void deactivateForDeletedBoard(long boardId) {
        deactivate(boardId, DELETED_REASON);
    }

    @Transactional
    public void featureManually(long boardId, long actorAccountId, String reason) {
        if (!boardRepository.existsByIdAndStateAndHiddenByReportFalse(boardId, SoftDeleteState.ACTIVE)) {
            return;
        }
        boardFeaturedRepository.findById(boardId)
                .ifPresentOrElse(
                        featured -> featured.activateManually(actorAccountId, reason),
                        () -> boardFeaturedRepository.save(BoardFeatured.manualFeature(boardId, actorAccountId, reason))
                );
    }

    @Transactional
    public void unfeatureManually(long boardId) {
        deactivate(boardId, MANUAL_UNFEATURE_REASON);
    }

    private void deactivate(long boardId, String reason) {
        boardFeaturedRepository.findById(boardId)
                .ifPresent(featured -> featured.deactivate(reason));
    }
}
