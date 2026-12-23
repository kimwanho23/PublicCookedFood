package kwh.PublicCookedFood.notification.service;

import kwh.PublicCookedFood.board.service.comment.CommentTargetPath;
import kwh.PublicCookedFood.notification.domain.BoardNotificationTarget;
import kwh.PublicCookedFood.notification.domain.CommentNotificationTarget;
import kwh.PublicCookedFood.notification.domain.Notification;
import kwh.PublicCookedFood.notification.domain.NotificationTarget;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class NotificationTargetPathResolver {

    private final NotificationCommentTargetPathService notificationCommentTargetPathService;

    public CommentTargetPathIndex precomputePaths(Collection<Notification> notifications, long receiverId) {
        Map<Long, List<Long>> commentIdsByBoardId = groupCommentIdsByBoardId(notifications);
        if (commentIdsByBoardId.isEmpty()) {
            return CommentTargetPathIndex.empty();
        }

        LinkedHashMap<CommentTargetKey, CommentTargetPath> targetPaths = new LinkedHashMap<>();
        notificationCommentTargetPathService.buildCommentTargetPathsByBoardId(commentIdsByBoardId, receiverId)
                .forEach((boardId, resolvedPaths) -> resolvedPaths.forEach((commentId, targetPath) ->
                        targetPaths.put(CommentTargetKey.of(boardId, commentId), targetPath)));
        return CommentTargetPathIndex.of(targetPaths);
    }

    public CommentTargetPath resolveTargetPath(Notification notification,
                                               long receiverId,
                                               CommentTargetPathIndex commentTargetPaths) {
        if (notification.getBoard().isHiddenByReport() && notification.isReportResult()) {
            return CommentTargetPath.of("/boards");
        }

        NotificationTarget target = notification.target();
        if (target instanceof BoardNotificationTarget boardTarget) {
            return CommentTargetPath.of("/boards/" + boardTarget.boardId());
        }
        CommentNotificationTarget commentTarget = (CommentNotificationTarget) target;

        return commentTargetPaths.find(commentTarget.boardId(), commentTarget.commentId())
                .orElseGet(() -> notificationCommentTargetPathService.buildCommentTargetPath(
                        commentTarget.boardId(),
                        commentTarget.commentId(),
                        receiverId
                ));
    }

    private Map<Long, List<Long>> groupCommentIdsByBoardId(Collection<Notification> notifications) {
        Map<Long, List<Long>> commentIdsByBoardId = new LinkedHashMap<>();
        for (Notification notification : notifications) {
            if (notification.target() instanceof CommentNotificationTarget commentTarget) {
                commentIdsByBoardId
                        .computeIfAbsent(commentTarget.boardId(), ignored -> new ArrayList<>())
                        .add(commentTarget.commentId());
            }
        }
        return commentIdsByBoardId;
    }
}
