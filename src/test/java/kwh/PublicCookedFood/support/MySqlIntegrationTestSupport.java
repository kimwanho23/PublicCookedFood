package kwh.PublicCookedFood.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * 실제 MySQL(InnoDB) 동작이 필요한 통합 테스트의 공통 설정.
 * Flyway 마이그레이션으로 운영과 같은 스키마·제약을 만든다.
 */
@Testcontainers(disabledWithoutDocker = true)
public abstract class MySqlIntegrationTestSupport {

    protected static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4.4")
            .withDatabaseName("public_cooked_food")
            .withUsername("test")
            .withPassword("test");

    static {
        // Docker가 없으면 @Testcontainers(disabledWithoutDocker = true)가 테스트를 건너뛴다.
        if (DockerClientFactory.instance().isDockerAvailable()) {
            MYSQL.start();
        }
    }

    @DynamicPropertySource
    static void mysqlProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.MySQLDialect");
        registry.add("spring.flyway.enabled", () -> "true");
    }
}
