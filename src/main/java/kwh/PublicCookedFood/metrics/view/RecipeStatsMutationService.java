package kwh.PublicCookedFood.metrics.view;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
@RequiredArgsConstructor
@Slf4j
public class RecipeStatsMutationService {

    private final RecipeStatsRepository recipeStatsRepository;

    @Transactional
    public void adjustBookmarkCount(Long recipeId, long delta) {
        if (recipeId == null || delta == 0L) {
            return;
        }

        if (delta < 0L) {
            // 감소는 기존 행에만 반영하고 0 미만으로 내려가지 않는다.
            recipeStatsRepository.addBookmarks(recipeId, delta);
            return;
        }
        // save()+catch는 지연 INSERT 실패를 잡지 못하고 트랜잭션을 rollback-only로 만들 수 있어 upsert로 처리한다.
        recipeStatsRepository.upsertAddBookmarks(recipeId, delta);
    }
}
