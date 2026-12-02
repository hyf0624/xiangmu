package com.intertion.diancai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.io.File;

@SpringBootApplication
public class DiancaiApplication {

    public static void main(String[] args) {
        // SQLite 不会自己建目录。这里的路径必须跟 application.yml 里的 url 一致，
        // 否则工作目录一变（比如 IDE 打开的是 backend），就会在别处建个空目录
        new File("E:/project/香木菜馆/data").mkdirs();
        SpringApplication.run(DiancaiApplication.class, args);
    }
}
