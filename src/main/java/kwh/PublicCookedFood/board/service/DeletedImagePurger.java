package kwh.PublicCookedFood.board.service;

import kwh.PublicCookedFood.storage.Images;
import kwh.PublicCookedFood.storage.Images.ImageStatus;
import kwh.PublicCookedFood.storage.ImagesRepository;
import kwh.PublicCookedFood.storage.StorageCategory;
import kwh.PublicCookedFood.storage.StorageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

/**
 * DELETED로 표시된 이미지의 파일을 지우고 메타데이터를 정리한다.
 *
 * <ul>
 *     <li>커밋된 삭제 요청만 처리한다(커밋 후 이벤트, 이후 정리 스케줄러의 재시도).</li>
 *     <li>삭제 직전에 참조를 다시 확인해, 다시 참조된 이미지는 ATTACHED로 복원한다.</li>
 *     <li>저장소 삭제에 실패하면 DELETED 행을 남겨 다음 실행에서 다시 시도한다.</li>
 * </ul>
 */
@Slf4j
@Component
public class DeletedImagePurger {

    public enum Outcome { PURGED, RESTORED, FAILED, SKIPPED }

    private final ImagesRepository imagesRepository;
    private final ImageReferenceService imageReferenceService;
    private final StorageService storageService;
    private final TransactionTemplate requiresNew;

    public DeletedImagePurger(ImagesRepository imagesRepository,
                              ImageReferenceService imageReferenceService,
                              StorageService storageService,
                              PlatformTransactionManager transactionManager) {
        this.imagesRepository = imagesRepository;
        this.imageReferenceService = imageReferenceService;
        this.storageService = storageService;
        this.requiresNew = new TransactionTemplate(transactionManager);
        // 커밋 후 리스너에서도 새 트랜잭션으로 실행되도록 REQUIRES_NEW를 쓴다.
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDeletionRequested(ImageDeletionRequestedEvent event) {
        try {
            purgeOne(event.imageId());
        } catch (RuntimeException e) {
            log.warn("이미지 파일 즉시 삭제에 실패했습니다. 정리 작업에서 다시 시도합니다. imageId={}", event.imageId(), e);
        }
    }

    /**
     * 실행당 최대 batchSize * maxBatches건을 ID 순서로 한 번씩 처리한다.
     * 실패한 건은 커서가 지나가므로 같은 실행에서 뒤의 건을 막지 않는다.
     */
    public PurgeSummary purgePending(int batchSize, int maxBatches) {
        long afterId = 0L;
        int purged = 0;
        int restored = 0;
        int failed = 0;
        for (int batch = 0; batch < maxBatches; batch++) {
            List<Long> ids = imagesRepository.findIdsByStatusAfter(ImageStatus.DELETED, afterId, PageRequest.of(0, batchSize));
            if (ids.isEmpty()) {
                break;
            }
            for (Long id : ids) {
                afterId = id;
                Outcome outcome = purgeOne(id);
                switch (outcome) {
                    case PURGED -> purged++;
                    case RESTORED -> restored++;
                    case FAILED -> failed++;
                    case SKIPPED -> {
                    }
                }
            }
            if (ids.size() < batchSize) {
                break;
            }
        }
        return new PurgeSummary(purged, restored, failed);
    }

    public Outcome purgeOne(Long imageId) {
        Outcome outcome = requiresNew.execute(status -> {
            Images image = imagesRepository.findById(imageId).orElse(null);
            if (image == null || image.getStatus() != ImageStatus.DELETED) {
                return Outcome.SKIPPED;
            }
            if (imageReferenceService.isImageReferenced(image)) {
                image.attach();
                return Outcome.RESTORED;
            }
            boolean fileDeleted = StorageCategory.resolveByUrl(image.getImgUrl())
                    .map(category -> storageService.delete(category, image.getSavedFilename()))
                    .orElse(true);
            if (!fileDeleted) {
                return Outcome.FAILED;
            }
            imagesRepository.deleteByIdAndStatus(imageId, ImageStatus.DELETED);
            return Outcome.PURGED;
        });
        return outcome == null ? Outcome.SKIPPED : outcome;
    }

    public record PurgeSummary(int purged, int restored, int failed) {
    }
}
