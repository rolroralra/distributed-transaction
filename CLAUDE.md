# Project Conventions

## Javadoc

### 코드 예시는 `<pre>{@code ... }</pre>` 로 감싼다

Javadoc 안에서 코드/설정 예시(Java, YAML, properties 등)를 보여줄 때는 `<pre>` 만 쓰지 말고 반드시 `{@code ...}` 로 감싼다.
`{@code}` 를 쓰면 `@`, `<`, `>`, `&` 같은 문자를 HTML 엔티티(`&#64;`, `&lt;` 등)로 이스케이프할 필요가 없고, Javadoc 태그로 잘못 해석되지도 않는다.

```java
/**
 * 설정 예시:
 *
 * <pre>{@code
 * twopc:
 *   xa:
 *     coordinator:
 *       enabled: true
 *       participants:
 *         productParticipant:
 *           url: http://localhost:8092
 * }</pre>
 */
```

주의사항:
- 여는 형태는 `<pre>{@code`, 닫는 형태는 `}</pre>` 이며, 닫는 `}</pre>` 는 별도 줄에 둔다.
- 예시 코드 안의 중괄호 `{ }` 는 반드시 짝이 맞아야 한다 (짝이 안 맞으면 `{@code}` 가 일찍 닫힌다).
- 한 줄짜리 인라인 코드는 `{@code foo()}` 를 사용한다 (`<code>` 태그 대신).
