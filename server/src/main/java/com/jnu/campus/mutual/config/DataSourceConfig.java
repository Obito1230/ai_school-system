package com.jnu.campus.mutual.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * SQLite 数据源：与旧版共用同一个 data/app.db，切换后端不需要迁移数据。
 *
 * <p>这里做了三件事，都是并发下踩过的坑：</p>
 * <ul>
 *   <li>WAL + busy_timeout：读写不互相阻塞；</li>
 *   <li>IMMEDIATE 事务：写事务一开始就拿写锁，避免“读事务升级写事务”失败；</li>
 *   <li>连接池：SQLite 在 Windows 上并发新建连接时，创建 -wal/-shm 可能失败并报
 *       SQLITE_READONLY；复用连接后这个竞态基本消失。</li>
 * </ul>
 */
@Configuration
public class DataSourceConfig {

    @Bean
    public DataSource dataSource(AppProperties props) throws IOException {
        Path file = props.dbFile();
        Files.createDirectories(file.getParent());

        SQLiteConfig cfg = new SQLiteConfig();
        cfg.setJournalMode(SQLiteConfig.JournalMode.WAL);
        cfg.setBusyTimeout(10000);
        cfg.setSynchronous(SQLiteConfig.SynchronousMode.NORMAL);
        cfg.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE);
        cfg.enforceForeignKeys(true);

        SQLiteDataSource sqlite = new SQLiteDataSource(cfg);
        sqlite.setUrl("jdbc:sqlite:" + file);

        HikariConfig hikari = new HikariConfig();
        hikari.setPoolName("sqlite-pool");
        hikari.setDataSource(sqlite);
        hikari.setMaximumPoolSize(8);
        hikari.setMinimumIdle(2);
        hikari.setConnectionTimeout(15000);
        hikari.setIdleTimeout(60000);
        return new HikariDataSource(hikari);
    }
}
