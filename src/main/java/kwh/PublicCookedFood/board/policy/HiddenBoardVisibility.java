package kwh.PublicCookedFood.board.policy;

import kwh.PublicCookedFood.account.domain.Account;
import kwh.PublicCookedFood.account.domain.Role;

/**
 * 신고 누적으로 숨김 처리된 게시글의 열람 정책.
 * 작성자와 관리자만 열람할 수 있고, 그 외 사용자에게는 존재하지 않는 게시글로 취급한다.
 */
public final class HiddenBoardVisibility {

    private HiddenBoardVisibility() {
    }

    public static boolean canView(Account viewer, Long authorAccountId) {
        if (viewer == null || viewer.getId() == null) {
            return false;
        }
        if (viewer.getAuthority() == Role.ADMIN) {
            return true;
        }
        return authorAccountId != null && authorAccountId.equals(viewer.getId());
    }
}
