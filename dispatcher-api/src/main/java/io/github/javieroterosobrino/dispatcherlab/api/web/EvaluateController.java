package io.github.javieroterosobrino.dispatcherlab.api.web;

import io.github.javieroterosobrino.dispatcherlab.core.DispatcherLab;
import io.github.javieroterosobrino.dispatcherlab.core.DispatcherLab.EvaluationReport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Dispatcher filter", description = "Evaluate test requests against AEM Dispatcher /filter rules")
public class EvaluateController {

    @PostMapping("/evaluate")
    @Operation(summary = "Evaluate requests against a /filter configuration",
            description = "Returns, for every request, its Sling decomposition, whether Dispatcher would allow it, "
                    + "the deciding rule (the last one that matches) and a trace of every rule.")
    public EvaluationReport evaluate(@Valid @RequestBody EvaluateRequest body) {
        return DispatcherLab.evaluate(body.config(), body.requests(), body.farm());
    }

    @GetMapping("/ping")
    @Operation(summary = "Liveness check, also used by the web UI to wake the service up")
    public Map<String, String> ping() {
        return Map.of("status", "ok");
    }
}
