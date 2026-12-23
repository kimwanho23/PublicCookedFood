package kwh.PublicCookedFood.config;

import kwh.PublicCookedFood.account.domain.Account;
import kwh.PublicCookedFood.account.domain.Role;
import kwh.PublicCookedFood.account.service.AccountService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaveRequestFilterUnitTest {

    @Mock
    private AccountService accountService;

    @InjectMocks
    private SaveRequestFilter saveRequestFilter;

    private Account account;

    @BeforeEach
    void setUp() {
        account = Account.builder()
                .id(1L)
                .email("filter@test.com")
                .name("filter")
                .authority(Role.USER)
                .loginMethod("Current")
                .build();
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(account, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void doFilter_skipsAccountLookupForStaticResources() throws Exception {
        for (String uri : List.of("/css/header.css", "/js/header.js", "/img/logo.png", "/images/a.jpg", "/files/a.pdf")) {
            MockFilterChain filterChain = new MockFilterChain();

            saveRequestFilter.doFilter(request(uri), new MockHttpServletResponse(), filterChain);

            assertThat(filterChain.getRequest()).isNotNull();
        }
        verifyNoInteractions(accountService);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    void doFilter_storesCurrentAccountForPageRequests() throws Exception {
        when(accountService.findById(1L)).thenReturn(Optional.of(account));
        MockHttpServletRequest request = request("/recipes");

        saveRequestFilter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(request.getAttribute(SaveRequestFilter.CURRENT_ACCOUNT_REQUEST_ATTRIBUTE)).isSameAs(account);
    }

    @Test
    void doFilter_clearsAuthenticationForPageRequestsWhenAccountIsGone() throws Exception {
        when(accountService.findById(1L)).thenReturn(Optional.empty());

        saveRequestFilter.doFilter(request("/recipes"), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    private MockHttpServletRequest request(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.setServletPath(uri);
        return request;
    }
}
