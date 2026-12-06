package kwh.PublicCookedFood.metrics.view;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class RecipeStatsMutationServiceUnitTest {

    @Mock
    private RecipeStatsRepository recipeStatsRepository;

    @InjectMocks
    private RecipeStatsMutationService recipeStatsMutationService;

    @Test
    void adjustBookmarkCount_upsertsWhenDeltaPositive() {
        recipeStatsMutationService.adjustBookmarkCount(10L, 1L);

        verify(recipeStatsRepository).upsertAddBookmarks(10L, 1L);
        verify(recipeStatsRepository, never()).addBookmarks(anyLong(), anyLong());
        verify(recipeStatsRepository, never()).save(any(RecipeStats.class));
    }

    @Test
    void adjustBookmarkCount_onlyDecrementsExistingRowWhenDeltaNegative() {
        recipeStatsMutationService.adjustBookmarkCount(12L, -1L);

        verify(recipeStatsRepository).addBookmarks(12L, -1L);
        verify(recipeStatsRepository, never()).upsertAddBookmarks(anyLong(), anyLong());
        verify(recipeStatsRepository, never()).save(any(RecipeStats.class));
    }

    @Test
    void adjustBookmarkCount_ignoresZeroDelta() {
        recipeStatsMutationService.adjustBookmarkCount(13L, 0L);

        verifyNoInteractions(recipeStatsRepository);
    }
}
