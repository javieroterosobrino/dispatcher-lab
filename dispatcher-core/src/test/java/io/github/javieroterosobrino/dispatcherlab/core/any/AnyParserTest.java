package io.github.javieroterosobrino.dispatcherlab.core.any;

import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode.Block;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode.Quote;
import io.github.javieroterosobrino.dispatcherlab.core.any.AnyNode.Scalar;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnyParserTest {

    @Test
    void parsesNestedBlocksScalarsAndComments() {
        Block doc = AnyParser.parse("""
                # global settings
                /farms {
                  /publish {            # the farm
                    /clientheaders { "*" }
                    /filter {
                      /0001 { /type "deny" /url "*" }
                      /0002 { /type "allow" /extension '(css|js)' }
                    }
                    /statfileslevel 2
                  }
                }
                """);

        Block publish = block(block(doc, "/farms"), "/publish");
        Block filter = block(publish, "/filter");
        assertThat(filter.entries()).extracting(AnyNode.Entry::name).containsExactly("/0001", "/0002");
        assertThat(filter.line()).isEqualTo(5);

        Scalar extension = (Scalar) block(filter, "/0002").get("/extension").orElseThrow().value();
        assertThat(extension.value()).isEqualTo("(css|js)");
        assertThat(extension.quote()).isEqualTo(Quote.SINGLE);
        assertThat(extension.isRegex()).isTrue();
        assertThat(extension.line()).isEqualTo(7);

        Scalar anonymous = (Scalar) block(publish, "/clientheaders").entries().getFirst().value();
        assertThat(anonymous.value()).isEqualTo("*");

        Scalar bare = (Scalar) publish.get("/statfileslevel").orElseThrow().value();
        assertThat(bare.value()).isEqualTo("2");
        assertThat(bare.quote()).isEqualTo(Quote.NONE);
    }

    @Test
    void keepsRegexBackslashesVerbatim() {
        Block doc = AnyParser.parse("/url '/content/[^/]+\\.html' /q \"a\\\"b\"");

        assertThat(((Scalar) doc.get("/url").orElseThrow().value()).value()).isEqualTo("/content/[^/]+\\.html");
        assertThat(((Scalar) doc.get("/q").orElseThrow().value()).value()).isEqualTo("a\\\"b");
    }

    @Test
    void hashInsideQuotesIsNotAComment() {
        Block doc = AnyParser.parse("/glob \"* /content#x\" # real comment");

        assertThat(((Scalar) doc.get("/glob").orElseThrow().value()).value()).isEqualTo("* /content#x");
    }

    @Test
    void parsesIncludesAndEnvironmentVariables() {
        Block doc = AnyParser.parse("""
                /docroot ${DOCROOT}
                /filter { $include "../filters/filters.any" }
                """);

        assertThat(((Scalar) doc.get("/docroot").orElseThrow().value()).value()).isEqualTo("${DOCROOT}");
        AnyNode.Entry include = block(doc, "/filter").entries().getFirst();
        assertThat(include.name()).isEqualTo("$include");
        assertThat(((Scalar) include.value()).value()).isEqualTo("../filters/filters.any");
    }

    @Test
    void reportsUnclosedBraceWithOpeningLine() {
        assertThatThrownBy(() -> AnyParser.parse("/filter {\n  /0001 { /type \"deny\" }\n"))
                .isInstanceOf(AnyParseException.class)
                .hasMessageContaining("Unclosed '{' opened on line 1");
    }

    @Test
    void reportsUnterminatedStringAtItsStart() {
        AnyParseException e = catchParse("/a \"ok\"\n/b \"never closed\n/c x");

        assertThat(e.line()).isEqualTo(2);
        assertThat(e.column()).isEqualTo(4);
    }

    @Test
    void reportsStrayClosingBrace() {
        AnyParseException e = catchParse("/a \"1\"\n}");

        assertThat(e).hasMessageContaining("Unexpected '}'");
        assertThat(e.line()).isEqualTo(2);
        assertThat(e.column()).isEqualTo(1);
    }

    @Test
    void reportsMissingValue() {
        assertThatThrownBy(() -> AnyParser.parse("/0001 { /type }"))
                .isInstanceOf(AnyParseException.class)
                .hasMessageContaining("Missing value for /type");
        assertThatThrownBy(() -> AnyParser.parse("/0001 { /type /url \"*\" }"))
                .isInstanceOf(AnyParseException.class)
                .hasMessageContaining("Missing value for /type");
    }

    @Test
    void limitsNestingDepth() {
        String deep = "/a {".repeat(AnyParser.MAX_DEPTH + 1) + "}".repeat(AnyParser.MAX_DEPTH + 1);

        assertThatThrownBy(() -> AnyParser.parse(deep))
                .isInstanceOf(AnyParseException.class)
                .hasMessageContaining("Nesting deeper than");
    }

    @Test
    void emptyDocumentIsAnEmptyBlock() {
        assertThat(AnyParser.parse("  # nothing\n").entries()).isEmpty();
    }

    private static Block block(Block parent, String name) {
        return (Block) parent.get(name).orElseThrow().value();
    }

    private static AnyParseException catchParse(String source) {
        try {
            AnyParser.parse(source);
        } catch (AnyParseException e) {
            return e;
        }
        throw new AssertionError("Expected a parse error");
    }
}
