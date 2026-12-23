package kwh.PublicCookedFood.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import kwh.PublicCookedFood.account.domain.Account;
import kwh.PublicCookedFood.account.dto.CustomAccountDetails;
import kwh.PublicCookedFood.account.service.AccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class SaveRequestFilter extends OncePerRequestFilter {

    public static final String CURRENT_ACCOUNT_REQUEST_ATTRIBUTE = SaveRequestFilter.class.getName() + ".currentAccount";
    public static final String NOTIFICATION_STREAM_URI = "/api/notifications/stream";

    private static final String HOME_PAGE_URI = "/recipes";
    private static final String LOGIN_PAGE_URI = "/u/login";
    private static final String SIGNUP_PAGE_URI = "/u/signup";
    private static final String ACCOUNT_RECOVER_URI_PATTERN = "/u/account/**";

    private static final RequestMatcher NOTIFICATION_STREAM_MATCHER = new AntPathRequestMatcher(NOTIFICATION_STREAM_URI);
    private static final RequestMatcher GUEST_ONLY_PAGE_MATCHER = new OrRequestMatcher(
            new AntPathRequestMatcher(LOGIN_PAGE_URI),
            new AntPathRequestMatcher(SIGNUP_PAGE_URI),
            new AntPathRequestMatcher(ACCOUNT_RECOVER_URI_PATTERN)
    );
    private static final RequestMatcher STATIC_RESOURCE_MATCHER = new OrRequestMatcher(
            new AntPathRequestMatcher("/css/**"),
            new AntPathRequestMatcher("/js/**"),
            new AntPathRequestMatcher("/img/**"),
            new AntPathRequestMatcher("/images/**"),
            new AntPathRequestMatcher("/files/**")
    );

    private final AccountService accountService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (isAuthenticated(authentication) && shouldResolveCurrentAccount(request)) {
            Account currentAccount = resolveCurrentAccount(authentication);
            if (currentAccount == null && extractAccountId(authentication.getPrincipal()) != null) {
                clearAuthentication(request);
                authentication = null;
            } else if (currentAccount != null) {
                request.setAttribute(CURRENT_ACCOUNT_REQUEST_ATTRIBUTE, currentAccount);
            }
        }

        if (isAuthenticated(authentication)) {
            if (GUEST_ONLY_PAGE_MATCHER.matches(request)) {
                response.sendRedirect(HOME_PAGE_URI);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean isAuthenticated(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }

    /**
     * 정적 파일은 로그인 여부와 관계없이 공개되므로 요청마다 계정을 조회하지 않는다.
     * 만료된 세션은 다음 페이지 요청에서 정리한다.
     */
    private boolean shouldResolveCurrentAccount(HttpServletRequest request) {
        if (request == null) {
            return true;
        }
        return !isNotificationStreamRequest(request) && !STATIC_RESOURCE_MATCHER.matches(request);
    }

    public static boolean isNotificationStreamRequest(HttpServletRequest request) {
        if (request == null) {
            return false;
        }
        return NOTIFICATION_STREAM_MATCHER.matches(request);
    }

    private Account resolveCurrentAccount(Authentication authentication) {
        Object principal = authentication == null ? null : authentication.getPrincipal();
        Long accountId = extractAccountId(principal);
        if (accountId == null) {
            return null;
        }
        return accountService.findById(accountId)
                .filter(account -> matchesAuthority(principal, account))
                .orElse(null);
    }

    private Long extractAccountId(Object principal) {
        if (principal instanceof CustomAccountDetails customAccountDetails) {
            Account account = customAccountDetails.getAccount();
            return account == null ? null : account.getId();
        }
        if (principal instanceof Account account) {
            return account.getId();
        }
        return null;
    }

    private boolean matchesAuthority(Object principal, Account account) {
        String principalRoleKey = extractRoleKey(principal);
        if (principalRoleKey == null || principalRoleKey.isBlank()) {
            return true;
        }
        if (account == null || account.getAuthority() == null || account.getAuthority().getKey() == null) {
            return false;
        }
        return principalRoleKey.equals(account.getAuthority().getKey());
    }

    private String extractRoleKey(Object principal) {
        if (principal instanceof CustomAccountDetails customAccountDetails) {
            Account account = customAccountDetails.getAccount();
            return account != null && account.getAuthority() != null ? account.getAuthority().getKey() : null;
        }
        if (principal instanceof Account account) {
            return account.getAuthority() == null ? null : account.getAuthority().getKey();
        }
        return null;
    }

    private void clearAuthentication(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        if (request == null) {
            return;
        }
        HttpSession session = request.getSession(false);
        if (session == null) {
            return;
        }
        session.removeAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        session.invalidate();
    }
}
