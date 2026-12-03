package com.intertion.diancai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.File;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;

/**
 * 每天自动备份数据库，保留最近 7 天。
 *
 * 备份用的是 SQLite 自己的 VACUUM INTO，它会写出一份完整一致的快照——
 * 直接 copy 那个 .db 文件是不行的，因为开着 WAL 的时候新数据还在 -wal 里。
 */
@Component
public class BackupService {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);

    /** 留几天的 */
    private static final int KEEP_DAYS = 7;

    private final JdbcTemplate jdbc;

    public BackupService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 启动时先备一份 */
    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        backupIfNeeded();
    }

    /** 每天上午 8:30 再备一份，一直开着不重启也不会漏 */
    @Scheduled(cron = "0 30 8 * * ?")
    public void onSchedule() {
        backupIfNeeded();
    }

    private void backupIfNeeded() {
        try {
            String dbPath = currentDbFile();
            if (dbPath == null || dbPath.isEmpty()) {
                log.debug("拿不到数据库文件路径，跳过备份");
                return;
            }
            File db = new File(dbPath);
            File dir = new File(db.getParentFile(), "backup");
            if (!dir.exists() && !dir.mkdirs()) {
                log.warn("建不出备份目录 {}", dir.getAbsolutePath());
                return;
            }

            String today = LocalDate.now().format(DateTimeFormatter.ISO_DATE);
            File target = new File(dir, "diancai-" + today + ".db");
            if (target.exists()) {
                log.debug("今天已经备过了：{}", target.getName());
                cleanOld(dir);          // 清理不受"今天备过没"影响，每次启动都扫一遍
                return;
            }

            // VACUUM INTO 要求目标文件不存在
            jdbc.execute("vacuum into '" + target.getAbsolutePath().replace('\\', '/') + "'");
            log.info("数据库已备份：{}（{} KB）", target.getName(), target.length() / 1024);

            cleanOld(dir);
        } catch (Exception e) {
            // 备份失败绝不能影响主流程
            log.warn("自动备份没成功：{}", e.getMessage());
        }
    }

    /** 当前实际在用的那个 db 文件（跟着配置走，不写死） */
    private String currentDbFile() {
        try {
            return jdbc.queryForObject(
                    "select file from pragma_database_list where name = 'main'", String.class);
        } catch (Exception e) {
            return null;
        }
    }

    private void cleanOld(File dir) {
        LocalDate limit = LocalDate.now().minusDays(KEEP_DAYS);
        File[] files = dir.listFiles((d, name) -> name.startsWith("diancai-") && name.endsWith(".db"));
        if (files == null || files.length == 0) {
            return;
        }
        Arrays.sort(files, Comparator.comparing(File::getName).reversed());
        for (File f : files) {
            String name = f.getName();
            String datePart = name.substring("diancai-".length(), name.length() - ".db".length());
            try {
                LocalDate d = LocalDate.parse(datePart);
                if (d.isBefore(limit) && f.delete()) {
                    log.info("清掉旧备份：{}", name);
                }
            } catch (Exception ignored) {
                // 名字不合规矩的就不管
            }
        }
    }
}
