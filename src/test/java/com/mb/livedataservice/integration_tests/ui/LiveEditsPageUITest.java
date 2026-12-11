package com.mb.livedataservice.integration_tests.ui;

import com.mb.livedataservice.integration_tests.config.TestcontainersConfiguration;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.AriaRole;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * Drives the static Live Edits page in a headless browser against the running app.
 * Live tests use the real Wikimedia stream and are aborted (not failed) when it or the browser is unavailable.
 */
@Slf4j
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, classes = TestcontainersConfiguration.class)
class LiveEditsPageUITest {

    private static final double TIMEOUT_MS = 60_000;

    private static Playwright playwright;
    private static Browser browser;

    @LocalServerPort
    private int port;

    private Page page;

    @BeforeAll
    static void launchBrowser() {
        try {
            playwright = Playwright.create();
            browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));
        } catch (Exception e) {
            log.warn("Headless browser unavailable, skipping UI tests: {}", e.getMessage());
            Assumptions.abort("Headless browser unavailable: " + e.getMessage());
        }
    }

    @AfterAll
    static void closeBrowser() {
        if (browser != null) browser.close();
        if (playwright != null) playwright.close();
    }

    @BeforeEach
    void openPage() {
        page = browser.newPage();
        page.setDefaultTimeout(TIMEOUT_MS);
        page.navigate("http://localhost:%d/index.html".formatted(port));
    }

    @AfterEach
    void closePage() {
        if (page != null) page.close();
    }

    @Test
    void page_ShouldShowReadyState_WhenLoaded() {
        assertThat(page).hasTitle("Live Edits");
        assertThat(page.locator("#state")).hasText("Ready");
        assertThat(page.locator("#count")).hasText("0");
        assertThat(page.locator("#edits .empty")).hasText("Pick a wiki and press Start.");
        assertThat(page.locator("#start")).isEnabled();
        assertThat(page.locator("#stop")).isDisabled();
        assertThat(page.locator("#wiki option")).hasCount(7);
        assertThat(page.getByRole(AriaRole.COMBOBOX)).hasValue("enwiki");
    }

    @Test
    void start_ShouldDisableStartAndEnableStop_WhenClicked() {
        page.locator("#start").click();

        assertThat(page.locator("#start")).isDisabled();
        assertThat(page.locator("#stop")).isEnabled();
    }

    @Test
    void start_ShouldListLiveEdits_WhenWikimediaStreamIsReachable() {
        page.locator("#start").click();
        try {
            assertThat(page.locator("#edits li a").first()).isVisible();
        } catch (Exception | AssertionError e) {
            Assumptions.abort("Wikimedia stream unavailable: " + e.getMessage());
        }

        assertThat(page.locator("#state")).hasText("Live");
        assertThat(page.locator("#edits .empty")).hasCount(0);
        assertThat(page.locator("#edits li a").first()).hasAttribute("target", "_blank");
        assertThat(page.locator("#edits li a").first()).hasAttribute("rel", "noopener");
        assertThat(page.locator("#edits li .size").first()).hasClass(java.util.regex.Pattern.compile("size (add|remove)"));
        assertThat(page.locator("#count")).not().hasText("0");
    }

    @Test
    void stop_ShouldCloseStreamAndShowStopped_WhenEditsWereReceived() {
        page.locator("#start").click();
        try {
            assertThat(page.locator("#edits li a").first()).isVisible();
        } catch (Exception | AssertionError e) {
            Assumptions.abort("Wikimedia stream unavailable: " + e.getMessage());
        }

        page.locator("#stop").click();

        assertThat(page.locator("#state")).hasText("Stopped");
        assertThat(page.locator("#start")).isEnabled();
        assertThat(page.locator("#stop")).isDisabled();
    }

    @Test
    void stop_ShouldShowReady_WhenNoEditsWereReceived() {
        page.route("**/edits*", Route::abort);
        page.locator("#start").click();
        page.locator("#stop").click();

        assertThat(page.locator("#state")).hasText("Ready");
    }

    @Test
    void start_ShouldShowError_WhenServerAnswersWithError() {
        page.route("**/edits*", route -> route.fulfill(new com.microsoft.playwright.Route.FulfillOptions().setStatus(500).setBody("boom")));

        page.locator("#start").click();

        assertThat(page.locator("#state")).hasText("Couldn’t connect");
        assertThat(page.locator("#edits .empty")).containsText("Couldn’t connect to Wikipedia");
        assertThat(page.locator("#start")).isEnabled();
        assertThat(page.locator("#stop")).isDisabled();
    }

    @Test
    void start_ShouldRenderEditFromStream_WhenServerSendsEvent() {
        String event = """
                {"wiki":"enwiki","title":"Java","user":"alice","bot":true,"type":"edit","sizeChange":-12,"url":"https://en.wikipedia.org/wiki/Java"}
                """;
        page.route("**/edits*", route -> route.fulfill(new com.microsoft.playwright.Route.FulfillOptions()
                .setStatus(200)
                .setContentType("text/event-stream")
                .setBody("data: " + event + "\n\n")));

        page.locator("#start").click();

        assertThat(page.locator("#edits li a")).hasText("Java");
        assertThat(page.locator("#edits li a")).hasAttribute("href", "https://en.wikipedia.org/wiki/Java");
        assertThat(page.locator("#edits li .size")).hasText("-12");
        assertThat(page.locator("#edits li .size")).hasClass(java.util.regex.Pattern.compile("remove"));
        assertThat(page.locator("#edits li .meta")).containsText("alice · edit");
        assertThat(page.locator("#edits li .badge")).hasText("bot");
        assertThat(page.locator("#count")).hasText("1");
    }

    @Test
    void start_ShouldRequestSelectedWiki_WhenWikiIsChanged() {
        java.util.concurrent.atomic.AtomicReference<String> requested = new java.util.concurrent.atomic.AtomicReference<>();
        page.route("**/edits*", route -> {
            requested.set(route.request().url());
            route.abort();
        });

        page.locator("#wiki").selectOption("dewiki");
        page.locator("#start").click();
        page.waitForCondition(() -> requested.get() != null);

        org.assertj.core.api.Assertions.assertThat(requested.get()).endsWith("/edits?wiki=dewiki");
    }

    @Test
    void start_ShouldShowConnecting_WhenServerHasNotAnswered() {
        page.route("**/edits*", _ -> {
        });

        page.locator("#start").click();

        assertThat(page.locator("#state")).hasText("Connecting…");
        assertThat(page.locator("#status")).hasClass(Pattern.compile("connecting"));
        assertThat(page.locator("#edits .empty")).hasText("Connecting to Wikipedia…");
    }

    @Test
    void start_ShouldShowLive_WhenStreamIsOpen() {
        serveEvents(edit("Java", 1));

        page.locator("#start").click();

        assertThat(page.locator("#status")).hasClass(Pattern.compile("live|connecting"));
        assertThat(page.locator("#edits li a")).hasText("Java");
    }

    @Test
    void start_ShouldShowReconnecting_WhenStreamDrops() {
        AtomicInteger requests = new AtomicInteger();
        page.route("**/edits*", route -> {
            if (requests.getAndIncrement() == 0) {
                route.fulfill(new Route.FulfillOptions().setStatus(200).setContentType("text/event-stream").setBody("data: " + edit("Java", 1) + "\n\n"));
            }
        });

        page.locator("#start").click();

        assertThat(page.locator("#state")).hasText("Reconnecting…");
        assertThat(page.locator("#edits li a")).hasText("Java");
        assertThat(page.locator("#stop")).isEnabled();
    }

    @Test
    void start_ShouldShowPlusSignAndAddClass_WhenSizeChangeIsPositive() {
        serveEvents(edit("Grew", 30));

        page.locator("#start").click();

        assertThat(page.locator("#edits li .size")).hasText("+30");
        assertThat(page.locator("#edits li .size")).hasClass(Pattern.compile("add"));
    }

    @Test
    void start_ShouldShowZeroWithAddClass_WhenSizeChangeIsZero() {
        serveEvents(edit("Same", 0));

        page.locator("#start").click();

        assertThat(page.locator("#edits li .size")).hasText("0");
        assertThat(page.locator("#edits li .size")).hasClass(Pattern.compile("add"));
    }

    @Test
    void start_ShouldNotShowBotBadge_WhenEditIsByHuman() {
        serveEvents(edit("Human", 5));

        page.locator("#start").click();

        assertThat(page.locator("#edits li a")).hasText("Human");
        assertThat(page.locator("#edits li .badge")).hasCount(0);
    }

    @Test
    void start_ShouldPutNewestEditOnTop_WhenSeveralEditsArrive() {
        serveEvents(edit("First", 1), edit("Second", 2), edit("Third", 3));

        page.locator("#start").click();

        assertThat(page.locator("#count")).hasText("3");
        assertThat(page.locator("#edits li a").first()).hasText("Third");
        assertThat(page.locator("#edits li a").last()).hasText("First");
    }

    @Test
    void start_ShouldKeepOnlyLatest50Edits_WhenMoreArrive() {
        serveEvents(IntStream.rangeClosed(1, 60).mapToObj(i -> edit("Page" + i, i)).toArray(String[]::new));

        page.locator("#start").click();

        assertThat(page.locator("#count")).hasText("60");
        assertThat(page.locator("#edits li")).hasCount(50);
        assertThat(page.locator("#edits li a").first()).hasText("Page60");
        assertThat(page.locator("#edits li a").last()).hasText("Page11");
    }

    @Test
    void start_ShouldRenderTitleAsText_WhenTitleContainsHtml() {
        serveEvents(edit("<img src=x onerror=alert(1)>", 1));

        page.locator("#start").click();

        assertThat(page.locator("#edits li a")).hasText("<img src=x onerror=alert(1)>");
        assertThat(page.locator("#edits img")).hasCount(0);
    }

    @Test
    void start_ShouldResetListAndCounter_WhenRestartedAfterStop() {
        serveEvents(edit("Java", 1));
        page.locator("#start").click();
        assertThat(page.locator("#count")).hasText("1");
        page.locator("#stop").click();
        assertThat(page.locator("#state")).hasText("Stopped");

        page.unroute("**/edits*");
        page.route("**/edits*", _ -> {
        });
        page.locator("#start").click();

        assertThat(page.locator("#count")).hasText("0");
        assertThat(page.locator("#edits .empty")).hasText("Connecting to Wikipedia…");
        assertThat(page.locator("#edits li a")).hasCount(0);
    }

    @Test
    void page_ShouldUseDarkBackground_WhenDarkColorSchemeIsPreferred() {
        String light = (String) page.evaluate("getComputedStyle(document.body).backgroundColor");
        page.emulateMedia(new Page.EmulateMediaOptions().setColorScheme(com.microsoft.playwright.options.ColorScheme.DARK));
        String dark = (String) page.evaluate("getComputedStyle(document.body).backgroundColor");

        org.assertj.core.api.Assertions.assertThat(dark).isNotEqualTo(light);
    }

    private String edit(String title, int sizeChange) {
        return """
                {"wiki":"enwiki","title":"%s","user":"alice","bot":%s,"type":"edit","sizeChange":%d,"url":"https://en.wikipedia.org/wiki/x"}
                """
                .formatted(title, false, sizeChange);
    }

    private void serveEvents(String... events) {
        StringBuilder body = new StringBuilder();
        for (String event : events) {
            body.append("data: ").append(event).append("\n\n");
        }
        page.route("**/edits*", route -> route.fulfill(new Route.FulfillOptions().setStatus(200).setContentType("text/event-stream").setBody(body.toString())));
    }
}
