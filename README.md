# 香木菜馆 · 每天点菜

自己线下吃饭算钱用的小页面。前台一个 HTML，后台 Spring Boot，数据存在**本地文件数据库**里，不连公司任何东西。

## 目录

```
香木菜馆/
├─ frontend/                       Vue 3 + Vite
│   ├─ index.html                  Vite 入口（只有个 #app）
│   ├─ vite.config.js              开发代理 /api → 8899，build 输出到后端 static
│   ├─ package.json
│   └─ src/
│       ├─ main.js
│       ├─ App.vue                 状态、轮询、保存都在这里
│       ├─ api.js                  接口封装
│       ├─ utils.js                菜名拆分、日期
│       ├─ style.css               全部样式
│       └─ components/
│           ├─ TopBar.vue          店名、日期、复制、打印
│           ├─ MenuPanel.vue       菜单 + 点选 + 粘贴拆分
│           ├─ PeopleTable.vue     人员表格
│           └─ Toast.vue           底部提示
├─ backend/
│   ├─ pom.xml
│   └─ src/main/
│       ├─ java/com/intertion/diancai/
│       │   ├─ DiancaiApplication.java
│       │   ├─ BoardController.java      接口 /api/*
│       │   ├─ BoardDao.java             SQL
│       │   ├─ DbMigrator.java           老库补字段、开 WAL
│       │   └─ ApiExceptionHandler.java  统一报错
│       └─ resources/
│           ├─ application.yml           端口、数据库
│           ├─ schema.sql                建表 + 初始菜单
│           └─ static/                   ← npm run build 的产物落在这里
├─ data/                           运行时生成，数据库文件在这
├─ start.bat
└─ README.md
```

## 改完代码自检

```bash
python verify.py
```

它会编译全部后端源码、起一个临时实例（默认 8898 端口，不碰你在跑的），然后走一遍：未登录被挡 → 管理员登录 → 读点菜板 → 加菜加人 → 写点单读回 → 确认状态 → 权限校验（普通用户 403）→ token 有效期 → 密码是哈希不是明文，最后把测试数据清掉、进程关掉。

输出「通过 N 项，失败 0 项」就是好的。

```bash
python verify.py --serve     # 只启动不关，用来手动点页面
```

它不是单元测试，依赖本地 Maven 仓库里的 jar（脚本顶部 `JARS` 列表），换机器或升依赖可能要改一下。真正发版还是 `mvn clean package`。

## 前端怎么改

```bash
cd frontend
npm install          # 第一次
npm run dev          # 开发模式，开 http://localhost:5173，改代码热更新
```

开发模式下 `/api` 会被 Vite 代理到 `localhost:8899`，所以要先在 IDEA 里把后端跑起来。

改完要发布：

```bash
npm run build
```

产物直接写进 `backend/src/main/resources/static/`，然后在 IDEA 里 Build → Rebuild Project、重启应用，或者 `mvn clean package` 打 jar。

打包时 `frontend/index.html` 会被塞进 jar 的 `static/` 下，所以前台改完要重新打包才生效。

## 自动备份

每次启动、以及每天上午 8:30，服务会把数据库整份备份到 `data\backup\`：

```
data\backup\diancai-2026-12-03.db
data\backup\diancai-2026-12-02.db
...
```

保留最近 **7 天**，更早的自动删掉。备份用的是 SQLite 的 `VACUUM INTO`，写出来的是一份完整一致的快照（直接复制 `.db` 文件不行——开着 WAL 的时候新数据还在 `-wal` 里）。

**恢复办法**：停掉服务，把某个 `diancai-YYYY-MM-DD.db` 复制出来改名成 `diancai.db`，覆盖 `data\diancai.db`，再启动。

## 数据在哪

SQLite 单文件库：`data/diancai.db`。

- 一个文件就是整个数据库，不装服务，不占端口，不连任何网络
- 备份就是拷这个文件
- 删了就是清空，下次启动自动重建表并塞回 11 道菜和两个人
- 跟公司、跟 192.168.2.3 都没关系

### 用 Navicat 看

1. Navicat 里「连接 → SQLite」
2. 连接名随便，比如 `香木菜馆`
3. 数据库文件选 `E:\project\香木菜馆\data\diancai.db`
   （文件要先启动一次应用才会生成）
4. 双击连接，三张表就在里面：`dc_menu` / `dc_person` / `dc_order`

在 Navicat 里改数据，页面 5 秒内会刷到最新；反过来也一样。

应用开着的时候 Navicat 也能连——`busy_timeout=5000` 就是为这个加的，谁在写另一个稍等片刻，不会报 database is locked。

三张表：

| 表 | 内容 |
|---|---|
| `dc_menu` | 菜单，`type` 为 `meat` / `veg`，`sort_no` 排序 |
| `dc_person` | 人员名单，全局共用，跟日期无关 |
| `dc_order` | 每人每天的点单，主键 `(day, person_id)` |

## 跑起来

IDEA：打开 `backend` 目录（认 pom.xml），运行 `DiancaiApplication`。

命令行：

```
cd backend
mvn clean package -DskipTests
cd ..
start.bat
```

或者 `java -jar backend\target\diancai-1.0.0.jar`。

一定要在**项目根目录**启动，否则 `./data` 会落在别处。

## 让别人能访问

1. `ipconfig` 查内网 IP，比如 192.168.30.24
2. 防火墙放行 8899（管理员 PowerShell）：

   ```
   netsh advfirewall firewall add rule name="diancai" dir=in action=allow protocol=TCP localport=8899
   ```

3. 别人浏览器打开 `http://192.168.30.24:8899/`
4. 想常开就把 start.bat 加到任务计划程序，或用 nssm 注册成服务

## 用户系统

打开页面先登录，登录后 7 天免登录（token 存在浏览器里）。

**初始账号**：第一次启动会自动建好，密码都是 `123456`

- 管理员：**何逸飞**
- 普通用户：侯坤、刘言平、崔世冲、史天赠、史天赐、张肖、宋欣达、朱哲烨、陈翼辉、陈弘羽、陈超、林凌彬、张俊杰、张香还、胡鹏、郑千奥、陈文翔

管理员登录后，顶栏会多一个「用户」按钮：加人、删人、重置密码。删掉的人立刻登不上，已有登录也会失效。

普通用户看不到这个按钮，只能点菜、改自己的密码。

**相关配置**（`application.yml`）：

```yaml
app:
  default-password: '123456'   # 新用户和首次预置的默认密码
  token-days: 7                # 登录有效期
```

改密码：顶栏「改密码」，改完全部设备要重新登录。

密码用 salt + sha256 存的，不是明文。token 是随机串，存在 `dc_token` 表里，过期时间写在 `expires_at`。

## 图片识别菜单（可选）

把菜单照片丢进去，自动认出菜名加进菜单，不用一个个手打。

**要先配一个视觉模型**，没配的话前端不会显示「识别菜单」按钮。接口是 OpenAI 兼容格式，换家只改 `backend/src/main/resources/application.yml` 里这三行：

```yaml
ai:
  vision:
    url: 'https://open.bigmodel.cn/api/paas/v4/chat/completions'
    key: '你的 API Key'
    model: 'glm-4v-flash'
```

常用两家：

| | url | model | 价格（元/百万 tokens） |
|---|---|---|---|
| 智谱 | `https://open.bigmodel.cn/api/paas/v4/chat/completions` | `glm-5.3-flash` | 输入 0.8 / 输出 2.8，一次识别约 0.002 元 |
| 智谱旗舰 | 同上 | `glm-5.4` | 输入 8 / 输出 28，没必要 |
| 阿里通义千问 | `https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions` | `qwen-vl-plus` | 有新用户额度 |

智谱的 key 在 https://open.bigmodel.cn 注册后，控制台「API Keys」里拿。

填完重启应用，左上角就会多出一个「识别菜单」按钮：拖图片进去 → 开始识别 → 勾掉认错的 → 加入菜单。

识别结果只进菜单，不会动已有的点单。

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/board?day=2026-12-02` | 整天数据：菜单 + 人员 + 各自填的内容 |
| PUT | `/api/order` | 保存某人点单 `{day, personId, content, confirmed}` |
| POST | `/api/person` | 加人 `{name}` |
| PUT | `/api/person/{id}` | 改名 `{name}` |
| DELETE | `/api/person/{id}` | 删人（连带他的点单） |
| POST | `/api/menu` | 加菜 `{type, name}` |
| DELETE | `/api/menu/{id}` | 删菜 |
| POST | `/api/auth/login` | 登录 `{username, password}` → `{token, user}` |
| GET | `/api/auth/me` | 当前登录的人 |
| POST | `/api/auth/logout` | 退出，作废 token |
| PUT | `/api/auth/password` | 改自己的密码 `{oldPassword, newPassword}` |
| GET | `/api/users` | 用户列表（管理员） |
| POST | `/api/users` | 加人 `{username, password?}`（管理员） |
| DELETE | `/api/users/{id}` | 删人（管理员，不能删自己） |
| PUT | `/api/users/{id}/password` | 重置密码（管理员） |
| GET | `/api/recognize/status` | 识别功能开没开 `{enabled}` |
| POST | `/api/recognize` | 上传菜单图片（multipart，字段名 `file`），返回 `{meat:[], veg:[]}` |

## 页面行为

- 输入即存，停顿 0.6 秒发一次请求
- 每 5 秒拉一次别人的填写，正在输入时不会被打断
- 每行末尾的 ✓ 是单人确认，确认后该行只读、变绿，再点取消
- 复制清单按人员顺序出行，只出菜品内容不带姓名，没填的留空序号
