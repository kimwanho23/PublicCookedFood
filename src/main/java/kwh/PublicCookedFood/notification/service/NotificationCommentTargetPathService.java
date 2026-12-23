package kwh.PublicCookedFood.notification.service;

import kwh.PublicCookedFood.board.service.comment.CommentTargetPath;

import java.util.Collection;
import java.util.Map;

public interface NotificationCommentTargetPathService {

    Map<Long, Map<Long, CommentTargetPath>> buildCommentTargetPathsByBoardId(
            Map<Long, ? extends Collection<Long>> commentIdsByBoardId,
            long receiverId);

    CommentTargetPath buildCommentTargetPath(long boardId, long commentId, long receiverId);
}
