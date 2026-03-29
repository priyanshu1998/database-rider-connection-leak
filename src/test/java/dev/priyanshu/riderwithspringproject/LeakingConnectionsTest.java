package dev.priyanshu.riderwithspringproject;

import static org.assertj.core.api.Assertions.assertThat;

import com.github.database.rider.core.api.configuration.DBUnit;
import com.github.database.rider.core.api.dataset.DataSet;
import com.github.database.rider.core.api.dataset.ExpectedDataSet;
import com.github.database.rider.core.api.dataset.SeedStrategy;
import com.github.database.rider.junit5.api.DBRider;
import java.sql.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;

@SpringBootTest
public class LeakingConnectionsTest {

  @Nested
  @Sql(
      statements = {
        "CREATE SCHEMA LEAK AUTHORIZATION sa;",
        "CREATE TABLE leak.USERS (id INTEGER NOT NULL,email VARCHAR(25),name VARCHAR(25),PRIMARY KEY (id))"
      })
  @DBUnit(cacheConnection = false, schema = "leak", executor = "leak", leakHunter = true)
  @DBRider(dataSourceBeanName = "userDataSource")
  @TestPropertySource(
      properties =
          "user.datasource.configuration.maximum-pool-size=2") // will fail if max pool-size < 3
  class UserDBTest {
    @Autowired public JdbcTemplate template;

    @BeforeEach
    @DataSet("users.yml")
    public void setUpUsers() {}

    @AfterEach
    @ExpectedDataSet("expectedAllUsers.yml")
    void afterEach() {}

    @Test
    @DataSet(value = "moreUsers.yml", strategy = SeedStrategy.INSERT)
    public void shouldListUsers() throws SQLException {
      assertThat(template.query("select count(*) from leak.USERS", (rs, rowNum) -> rs.getInt(1)))
          .contains(5);
    }
  }

  @Nested
  class CompanyDBTest {}
}
