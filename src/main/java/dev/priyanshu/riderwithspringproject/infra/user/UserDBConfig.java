package dev.priyanshu.riderwithspringproject.infra.user;

import com.zaxxer.hikari.HikariDataSource;
import dev.priyanshu.riderwithspringproject.model.user.UserRepository;
import jakarta.persistence.EntityManagerFactory;
import java.util.HashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.orm.jpa.EntityManagerFactoryBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@Configuration
@EnableTransactionManagement
@EnableJpaRepositories(
    entityManagerFactoryRef = "userEntityManagerFactory",
    basePackages = {
      "dev.priyanshu.riderwithspringproject.model.user",
      "dev.priyanshu.riderwithspringproject.infra.user"
    },
    transactionManagerRef = "userTransactionManager")
public class UserDBConfig {

  @Autowired private Environment env;

  @Primary
  @Bean(name = "userDataSourceProperties")
  @ConfigurationProperties("user.datasource")
  public DataSourceProperties dataSourceProperties() {
    return new DataSourceProperties();
  }

  @Primary
  @Bean(name = "userDataSource")
  @ConfigurationProperties("user.datasource.configuration")
  public DataSource dataSource(
      @Qualifier("userDataSourceProperties") DataSourceProperties userDataSourceProperties) {
    return userDataSourceProperties
        .initializeDataSourceBuilder()
        .type(HikariDataSource.class)
        .build();
  }

  @Bean(name = "userEntityManagerFactory")
  public LocalContainerEntityManagerFactoryBean entityManagerFactory(
      EntityManagerFactoryBuilder builder, @Qualifier("userDataSource") DataSource userDataSource) {

    Map<String, Object> properties = new HashMap<>();
    properties.put("hibernate.hbm2ddl.auto", env.getProperty("spring.jpa.hibernate.ddl-auto"));
    properties.put("hibernate.dialect", env.getProperty("spring.jpa.properties.hibernate.dialect"));
    return builder
        .dataSource(userDataSource)
        .properties(properties)
        .packages(UserRepository.class.getPackage().getName())
        .persistenceUnit("userPU")
        .build();
  }

  @Primary
  @Bean(name = "userTransactionManager")
  public PlatformTransactionManager transactionManager(
      @Qualifier("userEntityManagerFactory") EntityManagerFactory userEntityManagerFactory) {
    return new JpaTransactionManager(userEntityManagerFactory);
  }
}
