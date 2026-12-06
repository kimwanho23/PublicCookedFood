package kwh.PublicCookedFood.board.service.support;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

@Component
public class BoardContentSanitizer {

    /** 에디터(Tiptap YouTube 확장)가 만드는 임베드 주소의 호스트. */
    static final Set<String> ALLOWED_IFRAME_HOSTS = Set.of(
            "www.youtube.com",
            "youtube.com",
            "www.youtube-nocookie.com",
            "youtube-nocookie.com"
    );
    private static final String ALLOWED_IFRAME_PATH_PREFIX = "/embed/";

    /** YouTube 플레이어 동작에 필요한 권한만 부여한다. */
    static final String IFRAME_SANDBOX = "allow-scripts allow-same-origin allow-presentation allow-popups";

    /** 브라우저 2차 방어용 CSP. frame-src만 지정해 다른 리소스 로딩에는 영향을 주지 않는다. */
    public static final String FRAME_SRC_POLICY =
            "frame-src 'self' https://www.youtube.com https://www.youtube-nocookie.com";

    private static final Safelist BOARD_CONTENT_SAFELIST = Safelist.relaxed()
            .addTags("iframe")
            .addAttributes("iframe", "src", "title", "width", "height", "frameborder", "allow", "allowfullscreen")
            .addProtocols("img", "src", "http", "https")
            .addProtocols("iframe", "src", "https")
            .preserveRelativeLinks(true);

    public SanitizedBoardContent sanitize(String rawTitle, String rawContents) {
        return new SanitizedBoardContent(
                sanitizeTitle(rawTitle),
                sanitizeContents(rawContents)
        );
    }

    public String sanitizeTitle(String rawTitle) {
        return Jsoup.clean(rawTitle == null ? "" : rawTitle, Safelist.none());
    }

    public String sanitizeContents(String rawContents) {
        String cleaned = Jsoup.clean(rawContents == null ? "" : rawContents, BOARD_CONTENT_SAFELIST);
        if (!cleaned.contains("<iframe")) {
            return cleaned;
        }
        return restrictIframes(cleaned);
    }

    /**
     * 허용한 동영상 제공자의 HTTPS 임베드 주소만 남기고 sandbox를 강제한다.
     */
    private String restrictIframes(String cleanedHtml) {
        Document document = Jsoup.parseBodyFragment(cleanedHtml);
        for (Element iframe : document.select("iframe")) {
            if (!isAllowedEmbedSource(iframe.attr("src"))) {
                iframe.remove();
                continue;
            }
            iframe.attr("sandbox", IFRAME_SANDBOX);
            iframe.attr("referrerpolicy", "strict-origin-when-cross-origin");
        }
        return document.body().html();
    }

    static boolean isAllowedEmbedSource(String src) {
        if (src == null || src.isBlank()) {
            return false;
        }
        try {
            URI uri = new URI(src.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getUserInfo() != null) {
                return false;
            }
            if (uri.getPort() != -1 && uri.getPort() != 443) {
                return false;
            }
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            String path = uri.getPath() == null ? "" : uri.getPath();
            return ALLOWED_IFRAME_HOSTS.contains(host)
                    && path.startsWith(ALLOWED_IFRAME_PATH_PREFIX)
                    && path.length() > ALLOWED_IFRAME_PATH_PREFIX.length();
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
