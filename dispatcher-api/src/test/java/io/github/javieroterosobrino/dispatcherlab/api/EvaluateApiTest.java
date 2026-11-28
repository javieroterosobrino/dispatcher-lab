package io.github.javieroterosobrino.dispatcherlab.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "dispatcher-lab.requests-per-minute=1000",
        "dispatcher-lab.allowed-origins=https://cv.example.dev"
})
@AutoConfigureMockMvc
class EvaluateApiTest {

    @Autowired
    MockMvc mvc;

    @Test
    void evaluatesRequests() throws Exception {
        String body = """
                {
                  "config": "/filter {\\n /0001 { /type \\"deny\\" /url \\"*\\" }\\n /0002 { /type \\"allow\\" /path \\"/content/*\\" /extension '(html|json)' }\\n /0003 { /type \\"deny\\" /selectors 'infinity' }\\n}",
                  "requests": ["GET /content/site/en.html", "/content/site/en.infinity.json", "bad request line"]
                }
                """;

        mvc.perform(post("/api/v1/evaluate").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ruleCount").value(3))
                .andExpect(jsonPath("$.results[0].request.path").value("/content/site/en"))
                .andExpect(jsonPath("$.results[0].filter.allowed").value(true))
                .andExpect(jsonPath("$.results[0].filter.decidingRule").value("/0002"))
                .andExpect(jsonPath("$.results[0].filter.trace[1].conditions[1].kind").value("regex"))
                .andExpect(jsonPath("$.results[1].request.selectors[0]").value("infinity"))
                .andExpect(jsonPath("$.results[1].filter.allowed").value(false))
                .andExpect(jsonPath("$.results[1].filter.decidingRule").value("/0003"))
                .andExpect(jsonPath("$.results[1].filter.decidingRuleLine").value(4))
                .andExpect(jsonPath("$.results[2].error").isNotEmpty());
    }

    @Test
    void syntaxErrorIsProblemDetailWithPosition() throws Exception {
        mvc.perform(post("/api/v1/evaluate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"config\": \"/filter {\\n /0001 { /type \\\"deny\\\" }\", \"requests\": [\"/a\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Configuration syntax error"))
                .andExpect(jsonPath("$.line").value(2))
                .andExpect(jsonPath("$.detail").value("Unclosed '{' opened on line 1"));
    }

    @Test
    void answersInSpanishWhenAsked() throws Exception {
        mvc.perform(post("/api/v1/evaluate").contentType(MediaType.APPLICATION_JSON)
                        .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
                        .content("{\"config\": \"/filter {\\n /0001 { /type \\\"deny\\\" }\", \"requests\": [\"/a\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Error de sintaxis en la configuración"))
                .andExpect(jsonPath("$.detail").value("Falta cerrar la '{' abierta en la línea 1"));

        mvc.perform(post("/api/v1/evaluate").contentType(MediaType.APPLICATION_JSON)
                        .header("Accept-Language", "es")
                        .content("{\"config\": \"/filter { /0001 { /type \\\"maybe\\\" } }\", \"requests\": [\"GET\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diagnostics[0].message", containsString("no \"maybe\". Regla ignorada")))
                .andExpect(jsonPath("$.results[0].error", containsString("La URI debe empezar")));
    }

    @Test
    void fallsBackToEnglishForOtherLanguages() throws Exception {
        mvc.perform(post("/api/v1/evaluate").contentType(MediaType.APPLICATION_JSON)
                        .header("Accept-Language", "de-DE")
                        .content("{\"config\": \"/farms { }\", \"requests\": [\"/a\"]}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("No filter rules"));
    }

    @Test
    void missingFilterIs422() throws Exception {
        mvc.perform(post("/api/v1/evaluate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"config\": \"/farms { }\", \"requests\": [\"/a\"]}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("No filter rules"));
    }

    @Test
    void validatesInput() throws Exception {
        mvc.perform(post("/api/v1/evaluate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"config\": \"\", \"requests\": []}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsOversizedBody() throws Exception {
        String huge = "{\"config\": \"" + "#".repeat(200_000) + "\", \"requests\": [\"/a\"]}";

        mvc.perform(post("/api/v1/evaluate").contentType(MediaType.APPLICATION_JSON).content(huge))
                .andExpect(status().isContentTooLarge());
    }

    @Test
    void allowsConfiguredCorsOriginOnly() throws Exception {
        mvc.perform(options("/api/v1/evaluate")
                        .header("Origin", "https://cv.example.dev")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://cv.example.dev"));

        mvc.perform(options("/api/v1/evaluate")
                        .header("Origin", "https://evil.example.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    void pingAndOpenApiAreAvailable() throws Exception {
        mvc.perform(get("/api/v1/ping")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok"));
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/evaluate']").exists());
    }
}
