# Observability

**Status: partial (logging + correlation + actuator). Tracing export is a follow-up.**

- **Logging**: SLF4J with structured business-event logs (`event=...`, `outcome=...`,
  `organizationId=...`, `durationMs` where relevant). No PII, tokens, raw bodies or SQL in
  logs. Unexpected exceptions logged once at the `GlobalExceptionHandler` boundary with
  cause + `requestId`.
- **Correlation**: `RequestCorrelationFilter` generates a server `requestId` (returned as
  `X-Request-ID`, put in MDC, included in every error body), and accepts a bounded/sanitized
  client `X-Operation-ID`. MDC is cleared in a finally block so pooled threads don't leak.
- **Actuator**: `health` (with liveness/readiness probes) and `info` exposed; details hidden.
- **Audit**: security/business audit is separate from operational logs
  (`authorization_audit`), written transactionally with the change.

## Follow-ups
Wire a Micrometer tracing bridge + OTLP/Zipkin exporter once a collector exists (the OTLP
bridge was removed to avoid exporting to a non-existent collector). Add request-summary
logging and metrics (p50/p95/p99, DB pool saturation) with low-cardinality labels.

Related: [error catalog](../contracts/error-catalog.md) · [known issues](../known-issues.md).
