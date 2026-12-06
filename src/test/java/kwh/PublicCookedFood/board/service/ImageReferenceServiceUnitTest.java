package kwh.PublicCookedFood.board.service;

import kwh.PublicCookedFood.account.repository.AccountRepository;
import kwh.PublicCookedFood.board.repository.BoardImageRepository;
import kwh.PublicCookedFood.storage.Images;
import kwh.PublicCookedFood.storage.Images.ImageStatus;
import kwh.PublicCookedFood.storage.ImagesRepository;
import kwh.PublicCookedFood.storage.StaleTempImageCleanupCommand;
import kwh.PublicCookedFood.userrecipe.repository.UserRecipeRepository;
import kwh.PublicCookedFood.userrecipe.repository.UserRecipeReviewRepository;
import kwh.PublicCookedFood.userrecipe.repository.UserRecipeStepRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ImageReferenceServiceUnitTest {

    @Mock private ImagesRepository imagesRepository;
    @Mock private BoardImageRepository boardImageRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private UserRecipeRepository userRecipeRepository;
    @Mock private UserRecipeStepRepository userRecipeStepRepository;
    @Mock private UserRecipeReviewRepository userRecipeReviewRepository;
    @Mock private ImageUrlSupport imageUrlSupport;
    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private ImageReferenceService imageReferenceService;

    @Test
    void deleteStaleTempImages_promotesReferencedTempSoItNoLongerBlocksLaterImages() {
        Images referenced = tempImage(1L, "/images/ref.jpg");
        Images unreferenced = tempImage(2L, "/images/free.jpg");
        when(imagesRepository.findStaleImages(eq(ImageStatus.TEMP), any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(referenced, unreferenced));
        when(boardImageRepository.existsByImage(referenced)).thenReturn(true);
        when(imagesRepository.updateStatusIfCurrent(1L, ImageStatus.TEMP, ImageStatus.ATTACHED)).thenReturn(1);
        when(imagesRepository.updateStatusIfCurrent(2L, ImageStatus.TEMP, ImageStatus.DELETED)).thenReturn(1);

        int processed = imageReferenceService.deleteStaleTempImages(
                new StaleTempImageCleanupCommand(LocalDateTime.now(), 10));

        assertThat(processed).isEqualTo(2);
        verify(imagesRepository).updateStatusIfCurrent(1L, ImageStatus.TEMP, ImageStatus.ATTACHED);
        verify(eventPublisher).publishEvent(new ImageDeletionRequestedEvent(2L));
        verify(eventPublisher, never()).publishEvent(new ImageDeletionRequestedEvent(1L));
    }

    private Images tempImage(long id, String url) {
        Images image = Images.createTemporary("orig.jpg", url.substring(url.lastIndexOf('/') + 1), url, "image/jpeg", 10L);
        ReflectionTestUtils.setField(image, "id", id);
        return image;
    }
}
