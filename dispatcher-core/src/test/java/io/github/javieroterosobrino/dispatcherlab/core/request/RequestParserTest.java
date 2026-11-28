package io.github.javieroterosobrino.dispatcherlab.core.request;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestParserTest {

    @Test
    void decomposesFullSlingUrl() {
        DispatcherRequest r = RequestParser.parse("GET /content/site/en.model.tidy.json/suffix/a.b?x=1&y=2 HTTP/1.1");

        assertThat(r.method()).isEqualTo("GET");
        assertThat(r.url()).isEqualTo("/content/site/en.model.tidy.json/suffix/a.b");
        assertThat(r.path()).isEqualTo("/content/site/en");
        assertThat(r.selectors()).containsExactly("model", "tidy");
        assertThat(r.selectorString()).isEqualTo("model.tidy");
        assertThat(r.extension()).isEqualTo("json");
        assertThat(r.suffix()).isEqualTo("/suffix/a.b");
        assertThat(r.query()).isEqualTo("x=1&y=2");
        assertThat(r.protocol()).isEqualTo("HTTP/1.1");
        assertThat(r.requestLine()).isEqualTo("GET /content/site/en.model.tidy.json/suffix/a.b?x=1&y=2 HTTP/1.1");
    }

    @Test
    void defaultsToGetAndHttp11() {
        DispatcherRequest r = RequestParser.parse("/content/site/en.html");

        assertThat(r.method()).isEqualTo("GET");
        assertThat(r.protocol()).isEqualTo("HTTP/1.1");
        assertThat(r.selectors()).isEmpty();
        assertThat(r.extension()).isEqualTo("html");
        assertThat(r.suffix()).isEmpty();
        assertThat(r.query()).isEmpty();
    }

    @ParameterizedTest(name = "{0} -> path={1} selectors={2} ext={3} suffix={4}")
    @CsvSource(delimiter = '|', nullValues = "-", value = {
            "/content/site/en                       | /content/site/en         | -           | -    | -",
            "/content/site/en.html                  | /content/site/en         | -           | html | -",
            "/content/site/en.infinity.json         | /content/site/en         | infinity    | json | -",
            "/content/dam/site/logo.png             | /content/dam/site/logo   | -           | png  | -",
            "/content/site/en.html/a/b              | /content/site/en         | -           | html | /a/b",
            "/content/site/en./foo                  | /content/site/en         | -           | -    | /foo",
            "/                                      | /                        | -           | -    | -",
    })
    void slingDecomposition(String uri, String path, String selectors, String extension, String suffix) {
        DispatcherRequest r = RequestParser.parse(uri);

        assertThat(r.path()).isEqualTo(path);
        assertThat(r.selectorString()).isEqualTo(selectors == null ? "" : selectors);
        assertThat(r.extension()).isEqualTo(extension == null ? "" : extension);
        assertThat(r.suffix()).isEqualTo(suffix == null ? "" : suffix);
    }

    @Test
    void etcClientlibsShowsWhyUrlIsPreferredOverPath() {
        // Dispatcher's naive decomposition splits at the first dot, so the path is just "/etc".
        DispatcherRequest r = RequestParser.parse("/etc.clientlibs/site/clientlibs/main.min.css");

        assertThat(r.path()).isEqualTo("/etc");
        assertThat(r.selectors()).isEmpty();
        assertThat(r.extension()).isEqualTo("clientlibs");
        assertThat(r.suffix()).isEqualTo("/site/clientlibs/main.min.css");
    }

    @Test
    void stripsSchemeHostAndFragment() {
        DispatcherRequest r = RequestParser.parse("https://www.example.com:443/content/site/en.html?q=1#top");

        assertThat(r.url()).isEqualTo("/content/site/en.html");
        assertThat(r.query()).isEqualTo("q=1");
    }

    @Test
    void hostOnlyUrlBecomesRoot() {
        assertThat(RequestParser.parse("https://www.example.com").url()).isEqualTo("/");
    }

    @Test
    void normalisesMethodAndProtocolCase() {
        DispatcherRequest r = RequestParser.parse("post /bin/form http/1.0");

        assertThat(r.method()).isEqualTo("POST");
        assertThat(r.protocol()).isEqualTo("HTTP/1.0");
    }

    @Test
    void dropsEmptySelectors() {
        assertThat(RequestParser.parse("/content/a..b.html").selectors()).isEqualTo(List.of("b"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "content/no-slash", "GET", "G3T /a", "GET /a HTTP/1.1 extra", "GET /a FTP"})
    void rejectsInvalidInput(String input) {
        assertThatThrownBy(() -> RequestParser.parse(input)).isInstanceOf(InvalidRequestException.class);
    }
}
