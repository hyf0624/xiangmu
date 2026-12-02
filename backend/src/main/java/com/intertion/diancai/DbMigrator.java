package com.intertion.diancai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 启动时做两件事：
 * 1. 给老库补字段、开 WAL
 * 2. 用户表空的话，建好管理员和初始那批人（密码统一 123456）
 */
@Component
public class DbMigrator implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DbMigrator.class);

    /** 管理员 + 初始用户，密码都是 123456，登录后各自可以改 */
    private static final String ADMIN = "何逸飞";
    private static final String[] INITIAL_USERS = {
            "侯坤", "刘言平", "崔世冲", "史天赠", "史天赐", "张肖", "宋欣达", "朱哲烨",
            "陈翼辉", "陈弘羽", "陈超", "林凌彬", "张俊杰", "张香还", "胡鹏", "郑千奥", "陈文翔"
    };
    @Value("${app.default-password}")
    private String defaultPassword;

    private final JdbcTemplate jdbc;
    private final UserDao users;

    public DbMigrator(JdbcTemplate jdbc, UserDao users) {
        this.jdbc = jdbc;
        this.users = users;
    }

    @Override
    public void run(ApplicationArguments args) {
        // WAL 模式：写完不阻塞读，多人同时用的时候明显更顺。设一次就写进文件里了
        try {
            String mode = jdbc.queryForObject("pragma journal_mode=WAL", String.class);
            log.info("journal_mode = {}", mode);
        } catch (Exception e) {
            log.warn("开 WAL 失败：{}", e.getMessage());
        }
        try {
            jdbc.execute("pragma synchronous=NORMAL");
        } catch (Exception e) {
            log.debug("synchronous 设置跳过：{}", e.getMessage());
        }

        try {
            jdbc.execute("alter table dc_order add column price real not null default 0");
            log.info("dc_order 补上 price 字段");
        } catch (Exception e) {
            log.debug("price 字段已存在：{}", e.getMessage());
        }

        // 人员表从"全局名单"改成"每天在场的人"，老库要补两列
        try {
            jdbc.execute("alter table dc_person add column biz_day varchar(10) not null default ''");
            log.info("dc_person 补上 biz_day 字段");
        } catch (Exception e) {
            log.debug("biz_day 已存在：{}", e.getMessage());
        }
        try {
            jdbc.execute("alter table dc_person add column user_id varchar(40) not null default ''");
            log.info("dc_person 补上 user_id 字段");
        } catch (Exception e) {
            log.debug("user_id 已存在：{}", e.getMessage());
        }
        try {
            jdbc.execute("create index if not exists idx_dc_person_day on dc_person(biz_day)");
        } catch (Exception e) {
            log.debug("索引跳过：{}", e.getMessage());
        }

        // 菜单也从"全局一份"改成"每天一份"
        try {
            jdbc.execute("alter table dc_menu add column biz_day varchar(10) not null default ''");
            log.info("dc_menu 补上 biz_day 字段");
        } catch (Exception e) {
            log.debug("biz_day 已存在：{}", e.getMessage());
        }
        try {
            // 菜单从"全局唯一"改成"每天唯一"，否则同名的菜没法出现在两天的菜单里
            jdbc.execute("drop index if exists uk_dc_menu");
            jdbc.execute("create unique index if not exists uk_dc_menu on dc_menu (biz_day, type, name)");
            log.info("菜单唯一索引已改成按日期");
        } catch (Exception e) {
            log.warn("菜单索引重建失败：{}", e.getMessage());
        }
        try {
            // 老数据没有日期，归到今天，别让老板明天打开发现菜单空了
            int n = jdbc.update("update dc_menu set biz_day = ? where biz_day = '' or biz_day is null",
                    java.time.LocalDate.now().toString());
            if (n > 0) {
                log.info("{} 道老菜单已归到今天", n);
            }
        } catch (Exception e) {
            log.debug("归日期跳过：{}", e.getMessage());
        }

        seedUsers();
    }

    private void seedUsers() {
        if (users.count() > 0) {
            return;
        }
        String adminId = users.insert(ADMIN, defaultPassword, "admin");
        Map<String, Object> admin = new LinkedHashMap<String, Object>();
        admin.put("id", adminId);
        admin.put("username", ADMIN);
        log.info("建好管理员：{} / {}（请尽快改密码）", ADMIN, defaultPassword);

        for (String name : INITIAL_USERS) {
            users.insert(name, defaultPassword, "user");
        }
        log.info("初始用户 {} 个已建好，密码都是 {}", INITIAL_USERS.length, defaultPassword);
    }
}
