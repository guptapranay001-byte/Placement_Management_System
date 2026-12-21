package com.placement.config;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest
class Pt007DatasourceIsolationIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void applicationProperties_configureHikariTransactionReadCommitted() throws Exception {
        Properties baseProps = new Properties();
        try (InputStream is = new ClassPathResource("application.properties").getInputStream()) {
            baseProps.load(is);
        }
        assertThat(baseProps.getProperty("spring.datasource.hikari.transaction-isolation"))
                .isEqualTo("TRANSACTION_READ_COMMITTED");

        Properties testProps = new Properties();
        try (InputStream is = new ClassPathResource("application-test.properties").getInputStream()) {
            testProps.load(is);
        }
        assertThat(testProps.getProperty("spring.datasource.hikari.transaction-isolation"))
                .isEqualTo("TRANSACTION_READ_COMMITTED");
    }

    @Test
    void configuredHikariDataSourceAndActiveTransactions_useReadCommittedIsolation() throws SQLException {
        assertThat(dataSource).isInstanceOf(HikariDataSource.class);
        HikariDataSource hikari = (HikariDataSource) dataSource;
        assertThat(hikari.getTransactionIsolation()).isEqualTo("TRANSACTION_READ_COMMITTED");

        try (Connection directConn = dataSource.getConnection()) {
            assertThat(directConn.getTransactionIsolation()).isEqualTo(Connection.TRANSACTION_READ_COMMITTED);
        }

        Integer txIsolation = transactionTemplate.execute(status -> {
            Connection txConn = DataSourceUtils.getConnection(dataSource);
            try {
                return txConn.getTransactionIsolation();
            } catch (SQLException ex) {
                throw new IllegalStateException("Failed to inspect transaction isolation", ex);
            }
        });
        assertThat(txIsolation).isEqualTo(Connection.TRANSACTION_READ_COMMITTED);
    }
}
