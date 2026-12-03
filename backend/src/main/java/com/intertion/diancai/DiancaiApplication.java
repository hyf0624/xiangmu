package com.intertion.diancai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.io.File;

@SpringBootApplication
@EnableScheduling
public class DiancaiApplication {

    /** 和应用配置里那个默认值保持一致 */
    private static final String DEFAULT_DB = "data/diancai.db";

    public static void main(String[] args) {
        // SQLite 不会自己建目录。数据库位置可以用环境变量 DIANCAI_DB 指定，
        // 没指定就用工作目录下的 data/diancai.db。
        String dbPath = System.getenv("DIANCAI_DB");
        if (dbPath == null || dbPath.trim().isEmpty()) {
            dbPath = DEFAULT_DB;
        }
        ensureParentDir(dbPath);

        SpringApplication.run(DiancaiApplication.class, args);
    }

    private static void ensureParentDir(String dbPath) {
        String p = dbPath.replace('\\', '/');
        int cut = p.lastIndexOf('/');
        if (cut <= 0) {
            return;                       // 没写目录（比如直接 "diancai.db"），当前目录肯定在
        }
        File dir = new File(p.substring(0, cut));
        if (!dir.exists() && !dir.mkdirs()) {
            System.err.println("警告：建不出数据库目录 " + dir.getAbsolutePath() + "，启动可能会失败");
        }
    }
}
