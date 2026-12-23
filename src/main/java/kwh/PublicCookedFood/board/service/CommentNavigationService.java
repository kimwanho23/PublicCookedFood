package kwh.PublicCookedFood.board.service;

import kwh.PublicCookedFood.account.service.AccountBlockService;
import kwh.PublicCookedFood.board.domain.Comments;
import kwh.PublicCookedFood.board.facade.BoardViewer;
import kwh.PublicCookedFood.board.service.comment.CommentNavigationTargetResolver;
import kwh.PublicCookedFood.board.service.comment.CommentNavigationTargets;
import kwh.PublicCookedFood.board.service.comment.CommentTargetPath;
import kwh.PublicCookedFood.board.service.comment.CommentTargetPathQuery;
import kwh.PublicCookedFood.board.service.comment.CommentTargetPathsQuery;
import kwh.PublicCookedFood.board.service.comment.CommentVisibilityPolicy;
import kwh.PublicCookedFood.board.service.comment.VisibleRootCommentIndex;
import kwh.PublicCookedFood.board.service.comment.VisibleRootCommentIndexResolver;
import kwh.PublicCookedFood.board.service.support.BoardVisibilityCriteria;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class CommentNavigationService {

    public static final int DEFAULT_COMMENT_PAGE_SIZE = 50;
    public static final int MAX_COMMENT_PAGE_SIZE = 100;

    private final AccountBlockService accountBlockService;
    private final CommentVisibilityPolicy commentVisibilityPolicy;
    private final CommentNavigationTargetResolver commentNavigationTargetResolver;
    private final VisibleRootCommentIndexResolver visibleRootCommentIndexResolver;

    @Transactional(readOnly = true)
    public CommentTargetPath buildCommentTargetPath(CommentTargetPathQuery query) {
        return buildCommentTargetPaths(CommentTargetPathsQuery.of(
                query.boardId(),
                Collections.singletonList(query.commentId()),
                query.viewer(),
                query.pageSpec().pageSize()))
                .getOrDefault(query.commentId(), defaultBoardCommentsPath(query.boardId()));
    }

    @Transactional(readOnly = true)
    public Map<Long, CommentTargetPath> buildCommentTargetPaths(CommentTargetPathsQuery query) {
        if (query.commentIds().isEmpty()) {
            return Collections.emptyMap();
        }
        return buildCommentTargetPaths(
                query,
                commentNavigationTargetResolver.loadTargetComments(query.commentIds()),
                restrictedAccountIds(query.viewer())
        );
    }

    /**
     * 여러 게시글의 댓글 경로를 한 번에 만든다. 차단 목록과 대상 댓글은 게시글 수와 무관하게 한 번만 조회한다.
     */
    @Transactional(readOnly = true)
    public Map<Long, Map<Long, CommentTargetPath>> buildCommentTargetPathsByBoardId(
            Map<Long, ? extends Collection<Long>> commentIdsByBoardId,
            BoardViewer viewer) {
        List<CommentTargetPathsQuery> queries = commentIdsByBoardId.entrySet().stream()
                .map(entry -> CommentTargetPathsQuery.of(entry.getKey(), entry.getValue(), viewer))
                .filter(query -> !query.commentIds().isEmpty())
                .toList();
        if (queries.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<Long> commentIds = queries.stream()
                .flatMap(query -> query.commentIds().stream())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, Comments> targetCommentsById = commentNavigationTargetResolver.loadTargetComments(commentIds);
        Set<Long> blockedAccountIds = restrictedAccountIds(viewer);

        Map<Long, Map<Long, CommentTargetPath>> targetPathsByBoardId = new LinkedHashMap<>();
        for (CommentTargetPathsQuery query : queries) {
            targetPathsByBoardId.put(query.boardId(), buildCommentTargetPaths(query, targetCommentsById, blockedAccountIds));
        }
        return Collections.unmodifiableMap(targetPathsByBoardId);
    }

    private Map<Long, CommentTargetPath> buildCommentTargetPaths(CommentTargetPathsQuery query,
                                                                 Map<Long, Comments> targetCommentsById,
                                                                 Set<Long> blockedAccountIds) {
        String basePath = "/boards/" + query.boardId();
        int normalizedPageSize = query.pageSpec().pageSize();
        Set<Long> requestedCommentIds = query.commentIds();

        BoardVisibilityCriteria visibility = BoardVisibilityCriteria.of(blockedAccountIds);
        CommentNavigationTargets targets = commentNavigationTargetResolver.resolve(query, targetCommentsById, blockedAccountIds);
        VisibleRootCommentIndex visibleRootIndex = visibleRootCommentIndexResolver.resolve(
                query.boardId(),
                targets.targetRootParentIds(),
                visibility
        );

        Map<Long, List<Comments>> requestedRootRepliesByParentId = visibleRootIndex.repliesByParentId();

        Map<Long, CommentTargetPath> targetPaths = new LinkedHashMap<>();
        for (Long commentId : requestedCommentIds) {
            Comments targetComment = targets.targetCommentsById().get(commentId);
            if (!isNavigableTargetComment(targetComment, query.boardId(), blockedAccountIds)) {
                targetPaths.put(commentId, CommentTargetPath.of(basePath + "#board-comments"));
                continue;
            }

            boolean targetVisible = commentVisibilityPolicy.isReachable(targetComment, requestedRootRepliesByParentId)
                    && commentVisibilityPolicy.shouldDisplay(targetComment, requestedRootRepliesByParentId);
            if (!targets.rootParentIdByCommentId().containsKey(commentId)) {
                targetPaths.put(commentId, defaultBoardCommentsPath(query.boardId()));
                continue;
            }
            long rootParentId = targets.rootParentIdByCommentId().get(commentId);
            if (!visibleRootIndex.visibleParentIndexById().containsKey(rootParentId)) {
                targetPaths.put(commentId, defaultBoardCommentsPath(query.boardId()));
                continue;
            }
            int parentIndex = visibleRootIndex.visibleParentIndexById().get(rootParentId);

            int pageNumber = parentIndex / normalizedPageSize;
            String anchor = targetVisible ? "#comment-" + commentId : "#board-comments";
            targetPaths.put(
                    commentId,
                    CommentTargetPath.of(basePath + "?commentPage=" + pageNumber + "&commentSize=" + normalizedPageSize + anchor)
            );
        }
        return Collections.unmodifiableMap(new LinkedHashMap<Long, CommentTargetPath>(targetPaths));
    }

    private CommentTargetPath defaultBoardCommentsPath(long boardId) {
        return CommentTargetPath.of("/boards/" + boardId + "#board-comments");
    }

    private Set<Long> restrictedAccountIds(BoardViewer viewer) {
        Objects.requireNonNull(viewer, "viewer");
        return viewer.maybeAccountId()
                .map(accountBlockService::getViewRestrictedAccountIds)
                .orElseGet(Collections::emptySet);
    }

    private boolean isNavigableTargetComment(Comments targetComment, long boardId, Set<Long> blockedAccountIds) {
        return targetComment != null
                && targetComment.getBoard() != null
                && targetComment.getBoard().getId() != null
                && targetComment.getBoard().getId() == boardId
                && !commentVisibilityPolicy.isBlockedAuthor(targetComment, blockedAccountIds);
    }
}
