package kwh.PublicCookedFood.board.service.support;

import kwh.PublicCookedFood.board.domain.Board;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BoardThumbnailExtractorUnitTest {

    private final BoardThumbnailExtractor boardThumbnailExtractor = new BoardThumbnailExtractor();

    @Test
    void extract_findsFirstImageRegardlessOfTagForm() {
        BoardThumbnailExtractor.ThumbnailData result = boardThumbnailExtractor.extract(List.of(
                board(1L, "<p>text</p><img src=\"/images/a.jpg\"><img src=\"/images/b.jpg\">"),
                board(2L, "<IMG SRC='/images/c.jpg'>"),
                board(3L, "<image src=\"/images/d.jpg\">")
        ));

        assertThat(result.thumbnailUrlByBoardId())
                .containsEntry(1L, "/images/a.jpg")
                .containsEntry(2L, "/images/c.jpg")
                .containsEntry(3L, "/images/d.jpg");
    }

    @Test
    void extract_reportsNoImageWhenContentsHasNoUsableImage() {
        BoardThumbnailExtractor.ThumbnailData result = boardThumbnailExtractor.extract(List.of(
                board(1L, "<p>img src text only</p>"),
                board(2L, "<img src=\"data:image/png;base64,AAAA\">"),
                board(3L, " "),
                board(4L, null)
        ));

        assertThat(result.thumbnailUrlByBoardId()).isEmpty();
        assertThat(result.hasImageByBoardId()).hasSize(4).doesNotContainValue(true);
    }

    private Board board(Long id, String contents) {
        return Board.builder().id(id).title("title").contents(contents).build();
    }
}
