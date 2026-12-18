# DelayedPay CLI demo

Standalone JDK-only client. It lives outside `src/main/java` and `src/test/java`, so it does not
affect Spring Boot packaging, Spotless, or JaCoCo.

## Run

```bash
java cli/DelayedPayCli.java
```

Override the backend URL:

```bash
java cli/DelayedPayCli.java --base-url=http://localhost:8080
PAYLINK_BASE_URL=http://localhost:8080 java cli/DelayedPayCli.java
```

## Demo notes

- Payments and top-ups send idempotency as the JSON field `idempotencyKey`; the backend does not read
  an `Idempotency-Key` header. Use `r` at the key prompt to replay the last key.
- The TopUpNet callback helper sends `X-TopUpNet-Webhook-Secret`. It uses
  `TOPUPNET_WEBHOOK_SECRET` when set, otherwise prompts with the dev hint
  `dev-topupnet-webhook-secret`.
- The seeded POS terminal account ID used as the agent top-up default is
  `33333333-3333-3333-3333-333333333301`.
