# LeakingConnectionsTest: Detailed Walkthrough

`LeakingConnectionsTest` is a Spring Boot integration test designed to run against a real datasource and intentionally stress connection management. It combines JUnit 5 nested tests, Spring test support, and Database Rider (DBRider + DBUnit) dataset lifecycle hooks. The interesting part is that it both validates data correctness and, at the same time, exposes connection-pressure behavior in HikariCP.

The class-level bootstrap is straightforward:

```java
@SpringBootTest
public class LeakingConnectionsTest { ... }
```

`@SpringBootTest` starts a full application context, so `JdbcTemplate` and datasource beans are real. This is important because connection leak warnings come from actual pool usage, not a mock.

## 1) What `UserDBTest` configures

Most of the behavior is driven by annotations on the nested `UserDBTest` class:

```java
@Sql(statements = {
  "CREATE SCHEMA LEAK AUTHORIZATION sa;",
  "CREATE TABLE leak.USERS (id INTEGER NOT NULL,email VARCHAR(25),name VARCHAR(25),PRIMARY KEY (id))"
})
@DBUnit(cacheConnection = false, schema = "leak", executor = "leak", leakHunter = true)
@DBRider(dataSourceBeanName = "userDataSource")
@TestPropertySource(properties = "user.datasource.configuration.maximum-pool-size=2")
class UserDBTest { ... }
```

This combination means:

- The schema/table are created before test execution.
- DBRider uses `userDataSource`.
- DBUnit runs with connection caching disabled (`cacheConnection = false`), which can increase connection churn.
- Leak hunter is enabled (`leakHunter = true`), so DBRider compares open connections before/after execution.
- Hikari max pool size is forced to `2`, which is intentionally tiny and makes contention easier to reproduce.

## 2) Test lifecycle and data flow

The test uses datasets in three phases: pre-load, test-time insert, and post-test assertion.

```java
@BeforeEach
@DataSet("users.yml")
public void setUpUsers() {}

@Test
@DataSet(value = "moreUsers.yml", strategy = SeedStrategy.INSERT)
public void shouldListUsers() throws SQLException {
  assertThat(template.query("select count(*) from leak.USERS", (rs, rowNum) -> rs.getInt(1)))
      .contains(5);
}

@AfterEach
@ExpectedDataSet("expectedAllUsers.yml")
void afterEach() {}
```

The datasets make the intent very explicit:

```yaml
# users.yml
USERS:
  - ID: 1
  - ID: 2
  - ID: 3
```

```yaml
# moreUsers.yml
USERS:
  - ID: 4
  - ID: 5
```

```yaml
# expectedAllUsers.yml
USERS:
  - ID: 1
  - ID: 2
  - ID: 3
  - ID: 4
  - ID: 5
```

So the `contains(5)` assertion and `@ExpectedDataSet` both validate the same final idea from different angles: there should be five rows after insert.

## 3) How to read the Hikari log sequence

The key pool-stat lines show saturation:

```text
Pool stats (total=2/2, idle=0/2, active=2, waiting=1)
Timeout failure stats (total=2/2, idle=0/2, active=2, waiting=0)
```

Interpretation:

- `total=2/2`: pool reached configured maximum.
- `idle=0/2`: no free connection available.
- `active=2`: both connections are checked out.
- `waiting=1`: one requester is blocked waiting for a connection.

This is exactly what you expect when multiple callbacks (test logic + DBRider before/after hooks) overlap while max pool size is only 2.

## 4) Why leak detection appears in this run

The leak warning stack trace points to DBRider/JUnit callback phases:

```text
Connection leak detection triggered for org.hsqldb.jdbc.JDBCConnection@...
...
at com.github.database.rider.junit5.DBUnitExtension.afterEach(DBUnitExtension.java:136)
```

A second line then clarifies that the same connection was eventually returned:

```text
Previously reported leaked connection ... was returned to the pool (unleaked)
```

That pattern usually means the connection stayed checked out longer than leak threshold, not necessarily permanently lost. In this test, the combination of very small pool (`2`) and heavy callback activity (`@DataSet`, `@ExpectedDataSet`, leakHunter checks) makes this likely.

## 5) About the DBRider warning in the log

You also see:

```text
Could not find dataset annotation from callback method: ... afterEach()
```

This warning is emitted while DBRider inspects callback metadata. Here, `afterEach()` has `@ExpectedDataSet` (assertion annotation) but no `@DataSet` (seed annotation), so DBRider logs that lookup result. It is noisy, but secondary compared to the pool exhaustion/leak timing.

## 6) Why this test exists and what it demonstrates

This test is less about business logic and more about infrastructure behavior under constrained resources. The comment in code documents the intent:

```java
properties = "user.datasource.configuration.maximum-pool-size=2" // will fail if max pool-size < 3
```

In short, the test demonstrates that when pool capacity is too low relative to framework callback demand, DBRider/Hikari can hit connection timeout pressure and trigger leak detection warnings, even though the SQL assertion itself is simple.

## 7) Note on `CompanyDBTest`

The second nested class is currently a placeholder:

```java
@Nested
class CompanyDBTest {}
```

It does not participate in the observed log sequence; all relevant behavior comes from `UserDBTest`.

