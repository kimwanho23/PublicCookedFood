package kwh.PublicCookedFood.board.service.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BoardContentSanitizerUnitTest {

    private final BoardContentSanitizer boardContentSanitizer = new BoardContentSanitizer();

    @Test
    void sanitizeContents_stripsInlineStyles() {
        SanitizedBoardContent sanitized = boardContentSanitizer.sanitize(
                "<b>Title</b>",
                "<p><span style=\"font-size: 100px; font-family: fantasy; color: red;\">bad</span></p>"
        );

        assertThat(sanitized.title()).isEqualTo("Title");
        assertThat(sanitized.contents()).doesNotContain("style=");
    }

    @Test
    void sanitizeContents_keepsYoutubeEmbedAndForcesSandbox() {
        String contents = boardContentSanitizer.sanitizeContents(
                "<p>video</p><iframe src=\"https://www.youtube-nocookie.com/embed/abc123?controls=1\" width=\"640\" height=\"360\"></iframe>");

        assertThat(contents).contains("src=\"https://www.youtube-nocookie.com/embed/abc123?controls=1\"");
        assertThat(contents).contains("sandbox=\"" + BoardContentSanitizer.IFRAME_SANDBOX + "\"");
    }

    @Test
    void sanitizeContents_removesIframeFromUnlistedHost() {
        String contents = boardContentSanitizer.sanitizeContents(
                "<p>keep</p><iframe src=\"https://evil.example.com/login\"></iframe>");

        assertThat(contents).contains("<p>keep</p>");
        assertThat(contents).doesNotContain("<iframe").doesNotContain("evil.example.com");
    }

    @Test
    void sanitizeContents_removesIframeWithNonEmbedPathOrHttp() {
        String contents = boardContentSanitizer.sanitizeContents(
                "<iframe src=\"https://www.youtube.com/watch?v=abc\"></iframe>"
                        + "<iframe src=\"http://www.youtube.com/embed/abc\"></iframe>"
                        + "<iframe src=\"https://www.youtube.com.evil.com/embed/abc\"></iframe>");

        assertThat(contents).doesNotContain("<iframe");
    }

    @Test
    void sanitizeContents_ignoresAttackerSuppliedSandboxOverride() {
        String contents = boardContentSanitizer.sanitizeContents(
                "<iframe src=\"https://www.youtube.com/embed/abc\" sandbox=\"allow-top-navigation\"></iframe>");

        assertThat(contents).doesNotContain("allow-top-navigation");
        assertThat(contents).contains("sandbox=\"" + BoardContentSanitizer.IFRAME_SANDBOX + "\"");
    }
}
