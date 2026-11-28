package io.github.javieroterosobrino.dispatcherlab.api.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record EvaluateRequest(
        @Schema(description = "Dispatcher configuration in .any syntax: a farm file, a /filter block or just its rules",
                example = "/filter { /0001 { /type \"deny\" /url \"*\" } /0100 { /type \"allow\" /path \"/content/*\" /extension '(html|json)' } }")
        @NotBlank @Size(max = 65_536)
        String config,

        @Schema(description = "Test requests: '[METHOD] URI [PROTOCOL]', method defaults to GET",
                example = "[\"GET /content/site/en.html\", \"/content/site/en.infinity.json\"]")
        @NotEmpty @Size(max = 50)
        List<@NotBlank @Size(max = 2_048) String> requests,

        @Schema(description = "Farm to evaluate when the configuration has several (e.g. /publishfarm). Defaults to the first.")
        @Size(max = 128)
        String farm) {
}
