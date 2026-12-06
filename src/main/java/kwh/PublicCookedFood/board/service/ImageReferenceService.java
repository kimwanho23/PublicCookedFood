package kwh.PublicCookedFood.board.service;

import kwh.PublicCookedFood.board.domain.Board;
import kwh.PublicCookedFood.board.domain.BoardImage;
import kwh.PublicCookedFood.common.persistence.SoftDeleteState;
import kwh.PublicCookedFood.board.repository.BoardImageRepository;
import kwh.PublicCookedFood.account.repository.AccountRepository;
import kwh.PublicCookedFood.board.service.image.BoardImageSyncCommand;
import kwh.PublicCookedFood.storage.ImageLifecycleService;
import kwh.PublicCookedFood.storage.Images;
import kwh.PublicCookedFood.storage.Images.ImageStatus;
import kwh.PublicCookedFood.storage.ImagesRepository;
import kwh.PublicCookedFood.storage.ImageUrls;
import kwh.PublicCookedFood.storage.StaleTempImageCleanupCommand;
import kwh.PublicCookedFood.userrecipe.repository.UserRecipeRepository;
import kwh.PublicCookedFood.userrecipe.repository.UserRecipeReviewRepository;
import kwh.PublicCookedFood.userrecipe.repository.UserRecipeStepRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ImageReferenceService implements ImageLifecycleService {

    private static final Set<ImageStatus> LINKABLE_IMAGE_STATUSES = Set.of(ImageStatus.TEMP, ImageStatus.ATTACHED);

    private final ImagesRepository imagesRepository;
    private final BoardImageRepository boardImageRepository;
    private final AccountRepository accountRepository;
    private final UserRecipeRepository userRecipeRepository;
    private final UserRecipeStepRepository userRecipeStepRepository;
    private final UserRecipeReviewRepository userRecipeReviewRepository;
    private final ImageUrlSupport imageUrlSupport;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public void syncBoardImages(BoardImageSyncCommand command) {
        Board board = command.board();
        Set<String> currentImageUrls = imageUrlSupport.extractLocalImageUrls(command.htmlContent());
        List<BoardImage> boardImages = boardImageRepository.findAllByBoardWithImage(board);
        Map<String, BoardImage> boardImageByUrl = boardImages.stream()
                .filter(boardImage -> boardImage.getImage() != null && boardImage.getImage().getImgUrl() != null)
                .collect(Collectors.toMap(boardImage -> boardImage.getImage().getImgUrl(),
                        Function.identity(), (left, right) -> left));

        attachNewBoardImages(board, currentImageUrls, boardImageByUrl);
        detachRemovedBoardImages(boardImages, currentImageUrls);
    }

    @Transactional
    public void deleteBoardImages(Board board) {
        List<BoardImage> boardImages = boardImageRepository.findAllByBoardWithImage(board);
        for (BoardImage boardImage : boardImages) {
            Images image = boardImage.getImage();
            boardImageRepository.delete(boardImage);
            if (image != null) {
                cleanupImageIfUnlinked(image);
            }
        }
    }

    @Transactional
    public int deleteStaleTempImages(StaleTempImageCleanupCommand command) {
        LocalDateTime cutoff = command.cutoff();
        int batchSize = command.batchSize();
        if (cutoff == null || batchSize <= 0) {
            return 0;
        }

        Pageable pageable = PageRequest.of(0, batchSize);
        List<Images> staleTempImages = imagesRepository.findStaleImages(ImageStatus.TEMP, cutoff, pageable);

        // 반환값은 이번 배치에서 TEMP 상태를 벗어난 행 수다. 처리한 행은 다음 조회에 다시 나오지 않으므로
        // 참조 중인 행이 오래된 첫 배치를 계속 차지하지 않는다.
        int processedCount = 0;
        for (Images staleImage : staleTempImages) {
            if (isImageReferenced(staleImage)) {
                // 참조 중인데 TEMP로 남은 행은 사용 중인 이미지이므로 ATTACHED로 바로잡는다.
                if (imagesRepository.updateStatusIfCurrent(staleImage.getId(), ImageStatus.TEMP, ImageStatus.ATTACHED) > 0) {
                    processedCount++;
                }
                continue;
            }
            // 파일 삭제는 커밋 후 처리한다. 실패하면 DELETED 행이 남아 정리 작업이 다시 시도한다.
            if (imagesRepository.updateStatusIfCurrent(staleImage.getId(), ImageStatus.TEMP, ImageStatus.DELETED) > 0) {
                eventPublisher.publishEvent(new ImageDeletionRequestedEvent(staleImage.getId()));
                processedCount++;
            }
        }
        return processedCount;
    }

    /**
     * 게시글이나 사용자 데이터가 이미지를 참조하고 있는지 확인한다.
     */
    @Transactional(readOnly = true)
    public boolean isImageReferenced(Images image) {
        return boardImageRepository.existsByImage(image) || isImageReferencedByAnyUser(image);
    }

    @Transactional
    public void attachImagesIfPresent(ImageUrls imageUrls) {
        normalizeLocalImageUrls(imageUrls.values()).forEach(this::attachImageIfPresent);
    }

    @Transactional
    public void cleanupImagesByUrlIfUnlinked(ImageUrls imageUrls) {
        normalizeLocalImageUrls(imageUrls.values()).forEach(this::cleanupNormalizedImageUrlIfUnlinked);
    }

    private void attachNewBoardImages(Board board,
                                      Set<String> currentImageUrls,
                                      Map<String, BoardImage> boardImageByUrl) {
        for (String imageUrl : currentImageUrls) {
            if (boardImageByUrl.containsKey(imageUrl)) {
                continue;
            }
            imagesRepository.findByImgUrlAndStatusIn(imageUrl, LINKABLE_IMAGE_STATUSES)
                    .ifPresent(image -> {
                        image.attach();
                        boardImageRepository.findByBoardAndImage(board, image)
                                .orElseGet(() -> boardImageRepository.save(BoardImage.of(board, image)));
                    });
        }
    }

    private void detachRemovedBoardImages(List<BoardImage> boardImages, Set<String> currentImageUrls) {
        for (BoardImage boardImage : boardImages) {
            Images image = boardImage.getImage();
            if (image == null) {
                boardImageRepository.delete(boardImage);
                continue;
            }
            if (currentImageUrls.contains(image.getImgUrl())) {
                continue;
            }
            boardImageRepository.delete(boardImage);
            cleanupImageIfUnlinked(image);
        }
    }

    /**
     * 참조 해제와 같은 트랜잭션에서 DELETED로 표시해 삭제 요청을 기록한다.
     * 파일은 커밋된 요청만 삭제하므로, 이 트랜잭션이 롤백되면 기존 게시글의 이미지 파일이 그대로 남는다.
     */
    private void cleanupImageIfUnlinked(Images image) {
        if (isImageReferenced(image)) {
            return;
        }
        image.markDeleted();
        if (image.getId() != null) {
            eventPublisher.publishEvent(new ImageDeletionRequestedEvent(image.getId()));
        }
    }

    private boolean isImageReferencedByAnyUser(Images image) {
        if (image == null) {
            return false;
        }
        String imageUrl = image.getImgUrl();
        if (imageUrl == null || imageUrl.isBlank()) {
            return false;
        }
        return accountRepository.existsByProfileImageUrl(imageUrl)
                || userRecipeRepository.existsByThumbnailUrlAndState(imageUrl, SoftDeleteState.ACTIVE)
                || userRecipeStepRepository.existsByImageUrlAndRecipeState(imageUrl, SoftDeleteState.ACTIVE)
                || userRecipeReviewRepository.existsByImageUrlAndRecipeState(imageUrl, SoftDeleteState.ACTIVE);
    }

    private void attachImageIfPresent(String imageUrl) {
        normalizeImageUrl(imageUrl)
                .flatMap(url -> imagesRepository.findByImgUrlAndStatusIn(url, LINKABLE_IMAGE_STATUSES))
                .ifPresent(Images::attach);
    }

    private void cleanupNormalizedImageUrlIfUnlinked(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return;
        }
        imagesRepository.findByImgUrlAndStatusIn(imageUrl, LINKABLE_IMAGE_STATUSES)
                .ifPresent(this::cleanupImageIfUnlinked);
    }

    private Optional<String> normalizeImageUrl(String imageUrl) {
        return imageUrlSupport.normalizeLocalImageUrl(imageUrl);
    }

    private Set<String> normalizeLocalImageUrls(Set<String> imageUrls) {
        if (imageUrls == null || imageUrls.isEmpty()) {
            return Set.of();
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String imageUrl : imageUrls) {
            normalizeImageUrl(imageUrl).ifPresent(normalized::add);
        }
        return normalized;
    }

}
