package kwh.PublicCookedFood;

import jakarta.persistence.EntityManagerFactory;
import kwh.PublicCookedFood.account.domain.Account;
import kwh.PublicCookedFood.account.domain.Role;
import kwh.PublicCookedFood.account.repository.AccountRepository;
import kwh.PublicCookedFood.board.application.query.view.CommentNodeView;
import kwh.PublicCookedFood.board.domain.Board;
import kwh.PublicCookedFood.board.domain.Comments;
import kwh.PublicCookedFood.board.facade.BoardViewer;
import kwh.PublicCookedFood.board.repository.BoardRepository;
import kwh.PublicCookedFood.board.repository.CommentsRepository;
import kwh.PublicCookedFood.board.service.command.BoardSectionCommandService;
import kwh.PublicCookedFood.board.service.comment.CommentQueryService;
import kwh.PublicCookedFood.common.persistence.SoftDeleteState;
import kwh.PublicCookedFood.food.entity.RecipeReview;
import kwh.PublicCookedFood.food.entity.Recipe_INFO;
import kwh.PublicCookedFood.food.facade.RecipeDetailFacade;
import kwh.PublicCookedFood.food.repository.RecipeReviewRepository;
import kwh.PublicCookedFood.food.repository.Recipe_INFO_Repository;
import kwh.PublicCookedFood.notification.domain.Notification;
import kwh.PublicCookedFood.notification.dto.response.NotificationResponse;
import kwh.PublicCookedFood.notification.repository.NotificationRepository;
import kwh.PublicCookedFood.notification.service.NotificationService;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 자주 열리는 화면의 쿼리 수가 데이터 건수에 비례해 늘어나지 않는지와 조회 결과를 함께 확인한다.
 */
@SpringBootTest
class PageQueryCountIntegrationTest {

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private CommentQueryService commentQueryService;

    @Autowired
    private RecipeDetailFacade recipeDetailFacade;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private CommentsRepository commentsRepository;

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private RecipeReviewRepository recipeReviewRepository;

    @Autowired
    private Recipe_INFO_Repository recipeInfoRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private BoardSectionCommandService boardSectionCommandService;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Statistics statistics;

    @BeforeEach
    void setUp() {
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
    }

    @AfterEach
    void cleanUp() {
        statistics.setStatisticsEnabled(false);
        notificationRepository.deleteAll();
        commentsRepository.deleteAll(commentsRepository.findAll().stream().filter(comment -> comment.getParent() != null).toList());
        commentsRepository.deleteAll();
        boardRepository.deleteAll();
        recipeReviewRepository.deleteAll();
        recipeInfoRepository.deleteAll();
        accountRepository.deleteAll();
    }

    @Test
    void getNotifications_resolvesCommentPathsWithoutPerBoardLookups() {
        Account receiver = createAccount();
        Account actor = createAccount();
        List<String> expectedPaths = new ArrayList<>();
        int boardCount = 8;
        for (int i = 0; i < boardCount; i++) {
            Board board = createBoard(receiver);
            Comments root = createComment(board, actor, null, SoftDeleteState.ACTIVE);
            Comments reply = createComment(board, actor, root, SoftDeleteState.ACTIVE);
            notificationRepository.save(Notification.commentReply(receiver, actor, board, reply, "preview"));
            expectedPaths.add("/boards/" + board.getId() + "?commentPage=0&commentSize=50#comment-" + reply.getId());
        }

        Counted<Page<NotificationResponse>> counted =
                count(() -> notificationService.getNotifications(receiver.getId(), PageRequest.of(0, 8), false));

        assertThat(counted.value().getContent()).extracting(NotificationResponse::targetPath)
                .containsExactlyInAnyOrderElementsOf(expectedPaths);
        // 고정 비용(차단 목록·알림·대상 댓글) + 게시글별 루트 댓글·답글 조회 2건
        assertThat(counted.queries()).isEqualTo(7 + 2L * boardCount);
    }

    @Test
    void getCommentListWithReplies_loadsRepliesOnce() {
        Account author = createAccount();
        Board board = createBoard(author);
        Comments root = createComment(board, author, null, SoftDeleteState.ACTIVE);
        Comments reply = createComment(board, author, root, SoftDeleteState.ACTIVE);
        createComment(board, author, reply, SoftDeleteState.ACTIVE);
        Comments deletedWithReply = createComment(board, author, null, SoftDeleteState.DELETED);
        createComment(board, author, deletedWithReply, SoftDeleteState.ACTIVE);
        createComment(board, author, null, SoftDeleteState.DELETED);
        Comments last = createComment(board, author, null, SoftDeleteState.ACTIVE);

        Counted<Page<CommentNodeView>> firstPage = count(() -> commentQueryService.getCommentListWithReplies(
                board.getId(), PageRequest.of(0, 2), BoardViewer.anonymous()));
        Page<CommentNodeView> secondPage = commentQueryService.getCommentListWithReplies(
                board.getId(), PageRequest.of(1, 2), BoardViewer.anonymous());

        assertThat(firstPage.value().getTotalElements()).isEqualTo(3);
        assertThat(firstPage.value().getContent()).extracting(CommentNodeView::getId)
                .containsExactly(root.getId(), deletedWithReply.getId());
        CommentNodeView firstRoot = firstPage.value().getContent().get(0);
        assertThat(firstRoot.getReplies()).singleElement()
                .satisfies(view -> assertThat(view.getReplies()).hasSize(1));
        assertThat(firstPage.value().getContent().get(1).getReplies()).hasSize(1);
        assertThat(secondPage.getContent()).extracting(CommentNodeView::getId).containsExactly(last.getId());
        assertThat(firstPage.queries()).isEqualTo(2);
    }

    @Test
    void getCommentListWithReplies_countsRootsAcrossScanBatches() {
        Account author = createAccount();
        Board board = createBoard(author);
        int rootCount = 101;
        List<Long> rootIds = new ArrayList<>();
        for (int i = 0; i < rootCount; i++) {
            rootIds.add(createComment(board, author, null, SoftDeleteState.ACTIVE).getId());
        }

        Counted<Page<CommentNodeView>> lastPage = count(() -> commentQueryService.getCommentListWithReplies(
                board.getId(), PageRequest.of(2, 50), BoardViewer.anonymous()));

        assertThat(lastPage.value().getTotalElements()).isEqualTo(rootCount);
        assertThat(lastPage.value().getContent()).extracting(CommentNodeView::getId)
                .containsExactly(rootIds.get(rootCount - 1));
        // 100개 단위 배치 2번 × (루트 댓글 + 답글)
        assertThat(lastPage.queries()).isEqualTo(4);
    }

    @Test
    void deleteAllNotifications_deletesOnlyReceiversNotificationsInOneQuery() {
        Account receiver = createAccount();
        Account other = createAccount();
        Board board = createBoard(other);
        for (int i = 0; i < 3; i++) {
            notificationRepository.save(Notification.boardMention(receiver, other, board, "preview"));
        }
        notificationRepository.save(Notification.boardMention(other, receiver, board, "preview"));
        Long readId = notificationRepository.save(Notification.boardMention(receiver, other, board, "read")).getId();
        notificationService.markAsRead(receiver.getId(), readId);

        Counted<Long> unread = count(() -> notificationService.deleteAllNotifications(receiver.getId(), true));
        assertThat(unread.value()).isEqualTo(3);
        assertThat(unread.queries()).isEqualTo(1);
        assertThat(notificationRepository.existsById(readId)).isTrue();

        assertThat(notificationService.deleteAllNotifications(receiver.getId(), false)).isEqualTo(1);
        assertThat(notificationRepository.count()).isEqualTo(1);
    }

    @Test
    void loadRecipeDetail_doesNotQueryPerReview() {
        Recipe_INFO recipe = recipeInfoRepository.save(Recipe_INFO.builder()
                .rowNUM(700_001L).recipeID(700_001L).recipeNMKO("김치찌개").build());
        for (int i = 0; i < 5; i++) {
            recipeReviewRepository.save(RecipeReview.builder()
                    .account(createAccount()).recipe(recipe).rating(4).contents("review").build());
        }

        Counted<RecipeDetailFacade.RecipeDetailViewData> counted =
                count(() -> recipeDetailFacade.loadRecipeDetail(700_001L, null, false));

        assertThat(counted.value().reviews()).hasSize(5)
                .allSatisfy(review -> assertThat(review.accountName()).startsWith("query-"));
        assertThat(counted.value().reviewSummary().reviewCount()).isEqualTo(5);
        assertThat(counted.queries()).isEqualTo(7);
    }

    private <T> Counted<T> count(Supplier<T> action) {
        statistics.clear();
        T value = action.get();
        return new Counted<>(value, statistics.getPrepareStatementCount());
    }

    private Account createAccount() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return accountRepository.saveAndFlush(Account.builder()
                .email("query-" + suffix + "@test.com")
                .name("query-" + suffix)
                .authority(Role.USER)
                .loginMethod("Current")
                .build());
    }

    private Board createBoard(Account author) {
        return boardRepository.saveAndFlush(Board.builder()
                .title("query")
                .contents("<p>query</p>")
                .account(author)
                .section(boardSectionCommandService.ensureDefaultSection())
                .state(SoftDeleteState.ACTIVE)
                .hiddenByReport(false)
                .build());
    }

    private Comments createComment(Board board, Account author, Comments parent, SoftDeleteState state) {
        Comments comment = commentsRepository.saveAndFlush(Comments.builder()
                .board(board).account(author).contents("comment").parent(parent).state(state).build());
        String segment = String.format("%019d", comment.getId());
        if (parent == null) {
            comment.initializeThreadMetadata(comment.getId(), 0, segment);
        } else {
            comment.initializeThreadMetadata(parent.getEffectiveRootParentId(), parent.getDepth() + 1,
                    parent.getCommentPath() + "/" + segment);
        }
        return commentsRepository.saveAndFlush(comment);
    }

    private record Counted<T>(T value, long queries) {
    }
}
