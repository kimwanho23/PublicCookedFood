package kwh.PublicCookedFood.board.service.comment;

import kwh.PublicCookedFood.board.domain.Comments;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class VisibleRootCommentIndex {

    private final Map<Long, Integer> visibleParentIndexById;
    private final Map<Long, Comments> visibleRootCommentsById;
    private final Map<Long, List<Comments>> repliesByParentId;

    public VisibleRootCommentIndex(Map<Long, Integer> visibleParentIndexById,
                                   Map<Long, Comments> visibleRootCommentsById,
                                   Map<Long, List<Comments>> repliesByParentId) {
        this.visibleParentIndexById = visibleParentIndexById == null
                ? Collections.<Long, Integer>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<Long, Integer>(visibleParentIndexById));
        this.visibleRootCommentsById = visibleRootCommentsById == null
                ? Collections.<Long, Comments>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<Long, Comments>(visibleRootCommentsById));
        this.repliesByParentId = repliesByParentId == null
                ? Collections.<Long, List<Comments>>emptyMap()
                : Collections.unmodifiableMap(repliesByParentId);
    }

    public Map<Long, Integer> visibleParentIndexById() {
        return visibleParentIndexById;
    }

    public Map<Long, Comments> visibleRootCommentsById() {
        return visibleRootCommentsById;
    }

    public Map<Long, List<Comments>> repliesByParentId() {
        return repliesByParentId;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof VisibleRootCommentIndex)) {
            return false;
        }
        VisibleRootCommentIndex that = (VisibleRootCommentIndex) other;
        return Objects.equals(visibleParentIndexById, that.visibleParentIndexById)
                && Objects.equals(visibleRootCommentsById, that.visibleRootCommentsById)
                && Objects.equals(repliesByParentId, that.repliesByParentId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(visibleParentIndexById, visibleRootCommentsById, repliesByParentId);
    }
}
