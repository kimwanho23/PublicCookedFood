package kwh.PublicCookedFood.board.service.comment;

import kwh.PublicCookedFood.board.domain.Comments;
import kwh.PublicCookedFood.board.repository.CommentsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class CommentNavigationTargetResolver {

    private final CommentsRepository commentsRepository;
    private final CommentVisibilityPolicy commentVisibilityPolicy;

    public Map<Long, Comments> loadTargetComments(Collection<Long> commentIds) {
        return commentsRepository.findWithBoardAndParentByIdIn(commentIds).stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(Comments::getId, comment -> comment, (left, right) -> left, LinkedHashMap::new));
    }

    public CommentNavigationTargets resolve(CommentTargetPathsQuery query,
                                            Map<Long, Comments> targetCommentsById,
                                            Set<Long> blockedAccountIds) {
        Objects.requireNonNull(query, "query");
        Objects.requireNonNull(blockedAccountIds, "blockedAccountIds");

        Objects.requireNonNull(targetCommentsById, "targetCommentsById");

        Map<Long, Long> rootParentIdByCommentId = new LinkedHashMap<>();
        Set<Long> targetRootParentIds = new LinkedHashSet<>();
        for (Long commentId : query.commentIds()) {
            Comments targetComment = targetCommentsById.get(commentId);
            if (!isNavigableTargetComment(targetComment, query.boardId(), blockedAccountIds)) {
                continue;
            }
            long rootParentId = requirePersistedRootParentId(targetComment);
            rootParentIdByCommentId.put(commentId, rootParentId);
            targetRootParentIds.add(rootParentId);
        }

        return new CommentNavigationTargets(targetCommentsById, rootParentIdByCommentId, targetRootParentIds);
    }

    private boolean isNavigableTargetComment(Comments targetComment,
                                             long boardId,
                                             Set<Long> blockedAccountIds) {
        return targetComment != null
                && targetComment.getBoard() != null
                && targetComment.getBoard().getId() != null
                && targetComment.getBoard().getId() == boardId
                && !commentVisibilityPolicy.isBlockedAuthor(targetComment, blockedAccountIds);
    }

    private long requirePersistedRootParentId(Comments comment) {
        return Objects.requireNonNull(comment.getEffectiveRootParentId(), "comment.effectiveRootParentId");
    }
}
