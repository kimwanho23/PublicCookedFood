package kwh.PublicCookedFood.metrics.view;

import kwh.PublicCookedFood.board.repository.BoardRepository;
import kwh.PublicCookedFood.board.repository.BoardStatsRepository;
import kwh.PublicCookedFood.board.service.BoardViewCounterServiceImpl;
import kwh.PublicCookedFood.common.persistence.SoftDeleteState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ViewCounterServiceImplUnitTest {

    @Mock
    private BoardRepository boardRepository;

    @Mock
    private BoardStatsRepository boardStatsRepository;

    @InjectMocks
    private BoardViewCounterServiceImpl viewCounterService;

    @Test
    void increaseBoardViewAndGet_upsertsAndReturnsDbTotal() {
        when(boardRepository.existsByIdAndStateAndHiddenByReportFalse(1L, SoftDeleteState.ACTIVE)).thenReturn(true);
        when(boardStatsRepository.findTotalViewsByBoardId(1L)).thenReturn(Optional.of(101L));

        long result = viewCounterService.increaseBoardViewAndGet(1L);

        assertThat(result).isEqualTo(101L);
        verify(boardStatsRepository).upsertAddViews(1L, 1L);
    }

    @Test
    void increaseBoardViewAndGet_doesNotIncreaseInvisibleBoard() {
        when(boardRepository.existsByIdAndStateAndHiddenByReportFalse(2L, SoftDeleteState.ACTIVE)).thenReturn(false);
        when(boardStatsRepository.findTotalViewsByBoardId(2L)).thenReturn(Optional.of(7L));

        assertThat(viewCounterService.increaseBoardViewAndGet(2L)).isEqualTo(7L);
        verify(boardStatsRepository, never()).upsertAddViews(anyLong(), anyLong());
    }

    @Test
    void increaseBoardViewAndGet_propagatesDbFailureInsteadOfReportingSuccess() {
        when(boardRepository.existsByIdAndStateAndHiddenByReportFalse(3L, SoftDeleteState.ACTIVE)).thenReturn(true);
        when(boardStatsRepository.upsertAddViews(3L, 1L)).thenThrow(new DataAccessResourceFailureException("db down"));

        assertThatThrownBy(() -> viewCounterService.increaseBoardViewAndGet(3L))
                .isInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test
    void getBoardViewCounts_readsDbAndFillsMissingWithZero() {
        BoardStatsRepository.BoardViewCountProjection row = new BoardStatsRepository.BoardViewCountProjection() {
            @Override
            public Long getBoardId() {
                return 10L;
            }

            @Override
            public Long getTotalViews() {
                return 55L;
            }
        };
        when(boardStatsRepository.findViewCountsByBoardIdIn(Set.of(10L, 11L))).thenReturn(List.of(row));

        Map<Long, Long> counts = viewCounterService.getBoardViewCounts(List.of(10L, 11L));

        assertThat(counts).containsEntry(10L, 55L).containsEntry(11L, 0L);
    }
}
