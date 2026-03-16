package kwh.PublicCookedFood.board.service.command;

import kwh.PublicCookedFood.board.domain.BoardFeatured;
import kwh.PublicCookedFood.board.domain.BoardFeaturedStatus;
import kwh.PublicCookedFood.board.repository.BoardFeaturedRepository;
import kwh.PublicCookedFood.board.repository.BoardRepository;
import kwh.PublicCookedFood.board.service.query.BoardPolicyQueryService;
import kwh.PublicCookedFood.common.persistence.SoftDeleteState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BoardFeaturedCommandServiceUnitTest {

    @Mock
    private BoardFeaturedRepository boardFeaturedRepository;

    @Mock
    private BoardRepository boardRepository;

    @Mock
    private BoardPolicyQueryService boardPolicyQueryService;

    private BoardFeaturedCommandService boardFeaturedCommandService;

    @BeforeEach
    void setUp() {
        boardFeaturedCommandService = new BoardFeaturedCommandService(
                boardFeaturedRepository,
                boardRepository,
                boardPolicyQueryService
        );
    }

    @Test
    void syncAutoPromotion_createsFeaturedWhenThresholdIsSatisfied() {
        when(boardPolicyQueryService.getFeaturedLikeThreshold()).thenReturn(5);
        when(boardRepository.existsByIdAndStateAndHiddenByReportFalse(10L, SoftDeleteState.ACTIVE)).thenReturn(true);
        when(boardFeaturedRepository.findById(10L)).thenReturn(Optional.empty());

        boardFeaturedCommandService.syncAutoPromotion(10L, 5L);

        ArgumentCaptor<BoardFeatured> captor = ArgumentCaptor.forClass(BoardFeatured.class);
        verify(boardFeaturedRepository).save(captor.capture());
        BoardFeatured saved = captor.getValue();
        assertThat(saved.getBoardId()).isEqualTo(10L);
        assertThat(saved.getStatus()).isEqualTo(BoardFeaturedStatus.ACTIVE);
        assertThat(saved.getSelectedLikeThreshold()).isEqualTo(5);
    }

    @Test
    void syncAutoPromotion_doesNotSaveWhenBoardWasAlreadyFeatured() {
        when(boardPolicyQueryService.getFeaturedLikeThreshold()).thenReturn(5);
        when(boardRepository.existsByIdAndStateAndHiddenByReportFalse(10L, SoftDeleteState.ACTIVE)).thenReturn(true);
        when(boardFeaturedRepository.findById(10L)).thenReturn(Optional.of(BoardFeatured.autoPromote(10L, 5)));

        boardFeaturedCommandService.syncAutoPromotion(10L, 8L);

        verify(boardFeaturedRepository, never()).save(any(BoardFeatured.class));
    }

    @Test
    void deactivateForHiddenBoard_marksExistingFeaturedInactive() {
        BoardFeatured featured = BoardFeatured.autoPromote(22L, 4);
        when(boardFeaturedRepository.findById(22L)).thenReturn(Optional.of(featured));

        boardFeaturedCommandService.deactivateForHiddenBoard(22L);

        assertThat(featured.getStatus()).isEqualTo(BoardFeaturedStatus.INACTIVE);
        assertThat(featured.getUnfeaturedAt()).isNotNull();
    }
}
