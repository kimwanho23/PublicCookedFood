package kwh.PublicCookedFood.common;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.ui.Model;


public class Paging
{
    public static <T> void addPagingAttributes(Model model, Page<T> pageList, Pageable pageable) {
        int totalPages = pageList == null ? 0 : pageList.getTotalPages();
        int requestedPage = pageable == null ? 0 : pageable.getPageNumber();
        int currentPage = 0;
        int startPage = 0;
        int endPage = 0;
        boolean hasPreviousGroup = false;
        boolean hasNextGroup = false;

        if (totalPages > 0) {
            currentPage = Math.max(0, Math.min(requestedPage, totalPages - 1));
            int currentGroup = currentPage / 10;
            startPage = currentGroup * 10;
            endPage = Math.min(startPage + 9, totalPages - 1);
            hasPreviousGroup = startPage > 0;
            hasNextGroup = endPage < totalPages - 1;
        }

        model.addAttribute("currentPage", currentPage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("startPage", startPage);
        model.addAttribute("endPage", endPage);
        model.addAttribute("hasPreviousGroup", hasPreviousGroup);
        model.addAttribute("hasNextGroup", hasNextGroup);
    }
}
