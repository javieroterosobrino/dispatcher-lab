# Dispatcher Lab

[![CI](https://github.com/javieroterosobrino/dispatcher-lab/actions/workflows/ci.yml/badge.svg)](https://github.com/javieroterosobrino/dispatcher-lab/actions/workflows/ci.yml)

**An interactive tester for AEM Dispatcher rules.** Paste your farm configuration, type a few
requests, and see exactly what Dispatcher would do with each one, and *why*.

```
GET /content/site/en.infinity.json

  path       /content/site/en
  selectors  infinity
  extension  json

  /0001  deny   /url "*"                                     ✔ matched
  /0010  allow  /method '(GET|HEAD)' /path "/content/*" ...  ✔ matched
  /0030  deny   /selectors '(...|infinity|...)' ...          ✔ matched  ← deciding rule

  ⛔ BLOCKED by /0030 (line 7)
```

Dispatcher's "last matching rule wins" semantics, its naive Sling URL decomposition and the
difference between `"globs"` and `'regexes'` make filter bugs easy to write and hard to spot.
This tool makes them visible.

## Features (phase 1)

- **`.any` parser** with line/column error reporting: comments, nested farms, `${ENV}` variables, `$include` detection.
- **Sling decomposition** of each request (path, selectors, extension, suffix, query), the same purely syntactic split Dispatcher does.
- **`/filter` evaluation** with a full trace: every rule, every condition, the actual value it was compared with, and the deciding rule.
- **Diagnostics**: invalid regexes, missing `/type`, unknown properties, duplicate rule names, unresolved includes, deprecated `/glob`.
- **Safe with untrusted input**: regexes run on [RE2/J](https://github.com/google/re2j) (linear time, no ReDoS), plus input size limits, nesting limits and per-IP rate limiting.

## Matching semantics

| Rule value | Meaning |
|---|---|
| `"..."` | Glob: `*` any sequence, `?` one character, everything else literal |
| `'...'` | Regular expression |

- Patterns must match the **whole** value.
- Rules are evaluated top to bottom and the **last matching rule decides**. A rule with several properties matches only if all of them match.
- If no rule matches, the request is **allowed**, which is why filters should start with a deny-all rule.
- `/selectors` is matched against the selectors joined with dots (`model.tidy`); `/glob` against the request line (`GET /path?query HTTP/1.1`).

> These semantics follow Adobe's Dispatcher documentation. If you find a case where real Dispatcher
> behaves differently, please open an issue with the configuration and request.

## Run locally

Requires Java 21+ and Maven.

```bash
mvn verify
java -jar dispatcher-api/target/dispatcher-api-0.1.0-SNAPSHOT.jar
```

Then open http://localhost:8080/swagger-ui.html, or:

```bash
curl -s localhost:8080/api/v1/evaluate -H 'Content-Type: application/json' -d '{
  "config": "/filter { /0001 { /type \"deny\" /url \"*\" } /0002 { /type \"allow\" /path \"/content/*\" /extension \"html\" } }",
  "requests": ["/content/site/en.html", "/system/console"]
}'
```

### Native image

With GraalVM installed:

```bash
mvn -Pnative -pl dispatcher-api -am native:compile -DskipTests
./dispatcher-api/target/dispatcher-api
```

## API

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/v1/evaluate` | Evaluate requests against a configuration |
| `GET` | `/api/v1/ping` | Liveness check / warm-up |
| `GET` | `/v3/api-docs` | OpenAPI document |

Errors use RFC 9457 problem details. Syntax errors include `line` and `column`.

| Setting (env var) | Default | |
|---|---|---|
| `ALLOWED_ORIGINS` | `http://localhost:4321` | CORS origins, comma-separated |
| `REQUESTS_PER_MINUTE` | `60` | Per-client rate limit on `/api/**` |
| `TRUST_FORWARDED_FOR` | `false` | Use the proxy-appended `X-Forwarded-For` hop as client IP (set `true` on Cloud Run) |
| `PORT` | `8080` | HTTP port |

## Architecture

```
dispatcher-core   Plain Java 21, no framework: .any parser, request parser, filter engine
dispatcher-api    Spring Boot 4 REST layer: validation, problem details, CORS, rate limiting, OpenAPI
```

The core has a single dependency (RE2/J) so it can be reused elsewhere, e.g. in a CLI or a Maven plugin.

## Roadmap

- [x] Phase 1: parser, Sling decomposition, `/filter` evaluation, REST API
- [ ] Phase 2: `/cache/rules`, `/ignoreUrlParams`, docroot cache path
- [ ] Phase 3: best-practice linter, presets, shareable links
- [ ] Phase 4: `mod_rewrite` subset and `/virtualhosts`

## License

[MIT](LICENSE)
