package kwh.PublicCookedFood.board.service.query;

import kwh.PublicCookedFood.account.domain.Account;
import kwh.PublicCookedFood.account.domain.Role;
import kwh.PublicCookedFood.board.domain.Board;
import kwh.PublicCookedFood.common.persistence.SoftDeleteState;
import kwh.PublicCookedFood.board.dto.response.BoardDetailResponse;
import kwh.PublicCookedFood.board.repository.BoardRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BoardDetailQueryServiceUnitTest {

    private static final long AUTHOR_ID = 1L;
    private static final long OTHER_ID = 2L;
    private static final long ADMIN_ID = 3L;

    @Mock
    private BoardRepository boardRepository;

    private BoardDetailQueryService boardDetailQueryService;

    @BeforeEach
    void setUp() {
        boardDetailQueryService = new BoardDetailQueryService(boardRepository);
    }

    @Test
    void getBoardDetail_loadsActiveBoardAndMapsResponse() {
        Board board = Board.builder()
                .id(10L)
                .title("title")
                .contents("contents")
                .version(5L)
                .state(SoftDeleteState.ACTIVE)
                .hiddenByReport(false)
                .build();
        when(boardRepository.findByIdWithAccountAndState(10L, SoftDeleteState.ACTIVE)).thenReturn(Optional.of(board));

        BoardDetailResponse result = boardDetailQueryService.getBoardDetail(10L, null);

        assertThat(result.getId()).isEqualTo(10L);
        assertThat(result.getTitle()).isEqualTo("title");
        assertThat(result.getViews()).isNull();
        assertThat(result.getVersion()).isEqualTo(5L);
    }

    @Test
    void getBoardDetail_hidesReportedBoardFromAnonymousViewer() {
        stubHiddenBoard();

        assertThatThrownBy(() -> boardDetailQueryService.getBoardDetail(10L, null))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void getBoardDetail_hidesReportedBoardFromOtherUser() {
        stubHiddenBoard();

        assertThatThrownBy(() -> boardDetailQueryService.getBoardDetail(10L, account(OTHER_ID, Role.USER)))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void getBoardDetail_showsReportedBoardToAuthor() {
        stubHiddenBoard();

        BoardDetailResponse result = boardDetailQueryService.getBoardDetail(10L, account(AUTHOR_ID, Role.USER));

        assertThat(result.getId()).isEqualTo(10L);
    }

    @Test
    void getBoardDetail_showsReportedBoardToAdmin() {
        stubHiddenBoard();

        BoardDetailResponse result = boardDetailQueryService.getBoardDetail(10L, account(ADMIN_ID, Role.ADMIN));

        assertThat(result.getId()).isEqualTo(10L);
    }

    private void stubHiddenBoard() {
        Board board = Board.builder()
                .id(10L)
                .title("hidden")
                .contents("contents")
                .version(1L)
                .state(SoftDeleteState.ACTIVE)
                .account(account(AUTHOR_ID, Role.USER))
                .hiddenByReport(true)
                .build();
        when(boardRepository.findByIdWithAccountAndState(10L, SoftDeleteState.ACTIVE)).thenReturn(Optional.of(board));
    }

    private Account account(long id, Role role) {
        return Account.builder()
                .id(id)
                .email("user" + id + "@test.com")
                .name("user" + id)
                .authority(role)
                .loginMethod("Current")
                .build();
    }
}
