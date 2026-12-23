package kwh.PublicCookedFood.board.service.comment;

import kwh.PublicCookedFood.board.domain.Comments;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class VisibleRootCommentScanResult {

    private final List<Comments> selectedVisibleRootComments;
    private final long totalVisibleRootCount;
    private final Map<Long, Integer> trackedVisibleParentIndexById;
    private final Map<Long, Comments> trackedVisibleRootCommentsById;
    private final Map<Long, List<Comments>> repliesByParentId;

    public VisibleRootCommentScanResult(List<Comments> selectedVisibleRootComments,
                                        long totalVisibleRootCount,
                                        Map<Long, Integer> trackedVisibleParentIndexById,
                                        Map<Long, Comments> trackedVisibleRootCommentsById,
                                        Map<Long, List<Comments>> repliesByParentId) {
        if (totalVisibleRootCount < 0L) {
            throw new IllegalArgumentException("totalVisibleRootCount must not be negative");
        }
        this.selectedVisibleRootComments = selectedVisibleRootComments == null
                ? Collections.<Comments>emptyList()
                : Collections.unmodifiableList(selectedVisibleRootComments);
        this.totalVisibleRootCount = totalVisibleRootCount;
        this.trackedVisibleParentIndexById = trackedVisibleParentIndexById == null
                ? Collections.<Long, Integer>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<Long, Integer>(trackedVisibleParentIndexById));
        this.trackedVisibleRootCommentsById = trackedVisibleRootCommentsById == null
                ? Collections.<Long, Comments>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<Long, Comments>(trackedVisibleRootCommentsById));
        this.repliesByParentId = repliesByParentId == null
                ? Collections.<Long, List<Comments>>emptyMap()
                : Collections.unmodifiableMap(repliesByParentId);
    }

    public List<Comments> selectedVisibleRootComments() {
        return selectedVisibleRootComments;
    }

    public long totalVisibleRootCount() {
        return totalVisibleRootCount;
    }

    public Map<Long, Integer> trackedVisibleParentIndexById() {
        return trackedVisibleParentIndexById;
    }

    public Map<Long, Comments> trackedVisibleRootCommentsById() {
        return trackedVisibleRootCommentsById;
    }

    /**
     * 선택·추적된 루트 댓글의 답글. 스캔 중 이미 읽은 배치 단위 답글이라 다른 루트의 답글도 포함할 수 있다.
     */
    public Map<Long, List<Comments>> repliesByParentId() {
        return repliesByParentId;
    }
}
