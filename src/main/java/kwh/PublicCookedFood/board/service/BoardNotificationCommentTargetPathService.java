package kwh.PublicCookedFood.board.service;

import kwh.PublicCookedFood.board.service.comment.CommentTargetPathQuery;
import kwh.PublicCookedFood.board.service.comment.CommentTargetPath;
import kwh.PublicCookedFood.board.facade.BoardViewer;
import kwh.PublicCookedFood.notification.service.NotificationCommentTargetPathService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class BoardNotificationCommentTargetPathService implements NotificationCommentTargetPathService {

    private final CommentNavigationService commentNavigationService;

    @Override
    public Map<Long, Map<Long, CommentTargetPath>> buildCommentTargetPathsByBoardId(
            Map<Long, ? extends Collection<Long>> commentIdsByBoardId,
            long receiverId) {
        return commentNavigationService.buildCommentTargetPathsByBoardId(
                commentIdsByBoardId,
                BoardViewer.authenticated(receiverId)
        );
    }

    @Override
    public CommentTargetPath buildCommentTargetPath(long boardId, long commentId, long receiverId) {
        return commentNavigationService.buildCommentTargetPath(
                CommentTargetPathQuery.of(boardId, commentId, BoardViewer.authenticated(receiverId))
        );
    }
}
