package kwh.PublicCookedFood.board.service;

import kwh.PublicCookedFood.storage.Images;
import kwh.PublicCookedFood.storage.Images.ImageStatus;
import kwh.PublicCookedFood.storage.ImagesRepository;
import kwh.PublicCookedFood.storage.StorageCategory;
import kwh.PublicCookedFood.storage.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeletedImagePurgerUnitTest {

    @Mock
    private ImagesRepository imagesRepository;

    @Mock
    private ImageReferenceService imageReferenceService;

    @Mock
    private StorageService storageService;

    @Mock
    private PlatformTransactionManager transactionManager;

    private DeletedImagePurger purger;

    @BeforeEach
    void setUp() {
        purger = new DeletedImagePurger(imagesRepository, imageReferenceService, storageService, transactionManager);
    }

    @Test
    void purgeOne_deletesFileThenRow() {
        Images image = deletedImage(1L, "a.jpg");
        when(imagesRepository.findById(1L)).thenReturn(Optional.of(image));
        when(storageService.delete(StorageCategory.IMAGE, "a.jpg")).thenReturn(true);

        assertThat(purger.purgeOne(1L)).isEqualTo(DeletedImagePurger.Outcome.PURGED);
        verify(imagesRepository).deleteByIdAndStatus(1L, ImageStatus.DELETED);
    }

    @Test
    void purgeOne_keepsRowForRetryWhenStorageDeleteFails() {
        Images image = deletedImage(2L, "b.jpg");
        when(imagesRepository.findById(2L)).thenReturn(Optional.of(image));
        when(storageService.delete(StorageCategory.IMAGE, "b.jpg")).thenReturn(false);

        assertThat(purger.purgeOne(2L)).isEqualTo(DeletedImagePurger.Outcome.FAILED);
        verify(imagesRepository, never()).deleteByIdAndStatus(anyLong(), any());
        assertThat(image.getStatus()).isEqualTo(ImageStatus.DELETED);
    }

    @Test
    void purgeOne_restoresImageReferencedAgainBeforeDeletion() {
        Images image = deletedImage(3L, "c.jpg");
        when(imagesRepository.findById(3L)).thenReturn(Optional.of(image));
        when(imageReferenceService.isImageReferenced(image)).thenReturn(true);

        assertThat(purger.purgeOne(3L)).isEqualTo(DeletedImagePurger.Outcome.RESTORED);
        assertThat(image.getStatus()).isEqualTo(ImageStatus.ATTACHED);
        verify(storageService, never()).delete(any(), any());
    }

    @Test
    void purgePending_continuesPastFailingImagesWithinOneRun() {
        Images failing = deletedImage(10L, "f.jpg");
        Images ok = deletedImage(11L, "o.jpg");
        when(imagesRepository.findIdsByStatusAfter(eq(ImageStatus.DELETED), eq(0L), any(Pageable.class)))
                .thenReturn(List.of(10L));
        when(imagesRepository.findIdsByStatusAfter(eq(ImageStatus.DELETED), eq(10L), any(Pageable.class)))
                .thenReturn(List.of(11L));
        when(imagesRepository.findIdsByStatusAfter(eq(ImageStatus.DELETED), eq(11L), any(Pageable.class)))
                .thenReturn(List.of());
        when(imagesRepository.findById(10L)).thenReturn(Optional.of(failing));
        when(imagesRepository.findById(11L)).thenReturn(Optional.of(ok));
        when(storageService.delete(StorageCategory.IMAGE, "f.jpg")).thenReturn(false);
        when(storageService.delete(StorageCategory.IMAGE, "o.jpg")).thenReturn(true);

        DeletedImagePurger.PurgeSummary summary = purger.purgePending(1, 5);

        assertThat(summary.failed()).isEqualTo(1);
        assertThat(summary.purged()).isEqualTo(1);
        verify(imagesRepository).deleteByIdAndStatus(11L, ImageStatus.DELETED);
    }

    private Images deletedImage(long id, String savedFilename) {
        Images image = Images.createTemporary("orig.jpg", savedFilename, "/images/" + savedFilename, "image/jpeg", 10L);
        ReflectionTestUtils.setField(image, "id", id);
        image.markDeleted();
        return image;
    }
}
