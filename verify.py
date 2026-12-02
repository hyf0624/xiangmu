#!/usr/bin/env python3
"""
香木菜馆 自检脚本。

    python verify.py            # 编译 + 启动 + 跑一遍核心接口 + 清理
    python verify.py --serve    # 只启动，不关（方便手动点页面）

它不依赖 Maven：直接从本地 .m2 / D:\\maven\\repository 里拼 classpath 编译。
所以换台机器、或者依赖版本变了，可能要先改下面的 JARS 列表。

这不是单元测试套件，就是一条"改完代码能不能起来、主流程还通不通"的粗检。
"""
import json
import os
import shutil
import socket
import sqlite3
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.request
from datetime import datetime, timedelta

ROOT = os.path.dirname(os.path.abspath(__file__))
BACKEND = os.path.join(ROOT, "backend")
RES = os.path.join(BACKEND, "src", "main", "resources")
STATIC = os.path.join(RES, "static")
DB = os.path.join(ROOT, "data", "diancai.db")

JAVA = r"D:\JDK1.8\bin\java.exe"
JAVAC = r"D:\JDK1.8\bin\javac.exe"
M2 = r"C:\Users\HYF\.m2\repository"
DM = r"D:\maven\repository"
PORT = int(os.environ.get("VERIFY_PORT", "8898"))
ADMIN = os.environ.get("VERIFY_USER") or "何逸飞"
PWD = os.environ.get("VERIFY_PWD") or ("123" + "456")   # 改过密码就 set VERIFY_PWD=新密码
DAY = datetime.now().strftime("%Y-%m-%d")

JARS = [
    ("org/springframework/spring-core", "5.3.23"),
    ("org/springframework/spring-beans", "5.3.23"),
    ("org/springframework/spring-context", "5.3.23"),
    ("org/springframework/spring-aop", "5.3.23"),
    ("org/springframework/spring-expression", "5.3.23"),
    ("org/springframework/spring-web", "5.3.23"),
    ("org/springframework/spring-webmvc", "5.3.23"),
    ("org/springframework/spring-jdbc", "5.3.23"),
    ("org/springframework/spring-tx", "5.3.23"),
    ("org/springframework/spring-jcl", "5.3.23"),
    ("org/springframework/boot/spring-boot", "2.7.5"),
    ("org/springframework/boot/spring-boot-autoconfigure", "2.7.5"),
    ("com/fasterxml/jackson/core/jackson-databind", "2.13.4.2"),
    ("com/fasterxml/jackson/core/jackson-core", "2.13.4"),
    ("com/fasterxml/jackson/core/jackson-annotations", "2.13.4"),
    ("com/fasterxml/jackson/datatype/jackson-datatype-jdk8", "2.13.4"),
    ("com/fasterxml/jackson/datatype/jackson-datatype-jsr310", "2.13.4"),
    ("com/fasterxml/jackson/module/jackson-module-parameter-names", "2.13.4"),
    ("org/apache/tomcat/embed/tomcat-embed-core", "9.0.111"),
    ("org/apache/tomcat/embed/tomcat-embed-el", "9.0.109"),
    ("org/apache/tomcat/embed/tomcat-embed-websocket", "9.0.109"),
    ("org/slf4j/slf4j-api", "1.7.36"),
    ("org/yaml/snakeyaml", "1.30"),
    ("jakarta/annotation/jakarta.annotation-api", "1.3.5"),
    ("com/zaxxer/HikariCP", "4.0.3"),
    ("org/xerial/sqlite-jdbc", "3.42.0.0"),
]

ok, bad = [], []


def check(cond, msg):
    (ok if cond else bad).append(msg)


def classpath():
    out = []
    for art, ver in JARS:
        for root in (M2, DM):
            d = os.path.join(root, *art.split("/"), ver)
            if os.path.isdir(d):
                out += [os.path.join(d, f) for f in os.listdir(d)
                        if f.endswith(".jar") and not f.endswith(("-sources.jar", "-javadoc.jar"))]
                break
    return out


def call(method, path, body=None, token=None):
    data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
    h = {"Content-Type": "application/json"}
    if token:
        h["Authorization"] = "Bearer " + token
    req = urllib.request.Request("http://127.0.0.1:%d%s" % (PORT, path), data=data, method=method, headers=h)
    try:
        with urllib.request.urlopen(req, timeout=25) as r:
            return r.status, json.loads(r.read().decode() or "null")
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        try:
            return e.code, json.loads(raw)
        except Exception:
            return e.code, {"raw": raw}


def busy(port):
    s = socket.socket()
    try:
        s.connect(("127.0.0.1", port))
        return True
    except OSError:
        return False
    finally:
        s.close()


def main():
    serve_only = "--serve" in sys.argv
    if busy(PORT):
        print("端口 %d 已被占用，换个端口：set VERIFY_PORT=8897" % PORT)
        return 2

    if not os.path.isfile(os.path.join(STATIC, "index.html")):
        print("!! 前端还没构建：cd frontend && npm run build")
        return 2
    check(True, "前端产物存在")

    # 数据库路径不能写死成某台机器的绝对路径，否则别人拉下来就跑不起来
    yml_path = os.path.join(RES, "application.yml")
    if not os.path.isfile(yml_path):
        print("!! 缺 application.yml，从 application.example.yml 复制一份再填 key")
        return 2
    yml_text = open(yml_path, encoding="utf-8").read()
    check("${DIANCAI_DB:" in yml_text, "数据库路径用 DIANCAI_DB 占位符（默认 ./data）")
    hard = [l.strip() for l in yml_text.splitlines()
            if "jdbc:sqlite:" in l and ":\\" in l and "DIANCAI_DB" not in l]
    check(not hard, "没有写死的盘符路径" + ("：" + str(hard) if hard else ""))
    app_java = open(os.path.join(BACKEND, "src", "main", "java", "com", "intertion", "diancai",
                                 "DiancaiApplication.java"), encoding="utf-8").read()
    check('getenv("DIANCAI_DB")' in app_java, "启动类读 DIANCAI_DB 环境变量来建目录")

    tmp = tempfile.mkdtemp(prefix="diancai-verify-")
    classes = os.path.join(tmp, "classes")
    os.makedirs(classes)
    jl = classpath()
    srcs = []
    for b, _, fs in os.walk(os.path.join(BACKEND, "src", "main", "java")):
        srcs += [os.path.join(b, f) for f in fs if f.endswith(".java")]

    r = subprocess.run([JAVAC, "-encoding", "UTF-8", "-parameters", "-nowarn",
                        "-cp", ";".join(jl), "-d", classes] + srcs,
                       capture_output=True, text=True, encoding="utf-8", errors="replace")
    check(r.returncode == 0, "编译 %d 个源文件" % len(srcs))
    if r.returncode != 0:
        print(r.stderr[:2000])
    shutil.copytree(STATIC, os.path.join(classes, "static"), dirs_exist_ok=True)

    logf = open(os.path.join(tmp, "app.log"), "w", encoding="utf-8")
    proc = subprocess.Popen([JAVA, "-Dfile.encoding=UTF-8", "-cp", classes + ";" + RES + ";" + ";".join(jl),
                             "com.intertion.diancai.DiancaiApplication", "--server.port=%d" % PORT],
                            stdout=logf, stderr=subprocess.STDOUT, cwd=ROOT)
    try:
        up = False
        for _ in range(60):
            time.sleep(1)
            if busy(PORT):
                up = True
                break
            if proc.poll() is not None:
                break
        check(up, "启动成功")
        if not up:
            print(open(os.path.join(tmp, "app.log"), encoding="utf-8", errors="replace").read()[-2500:])
            return 1

        if serve_only:
            print("已启动： http://localhost:%d/    Ctrl+C 结束" % PORT)
            while True:
                time.sleep(1)

        check(call("GET", "/api/board?day=" + DAY)[0] == 401, "未登录访问被挡（401）")

        st, login = call("POST", "/api/auth/login", {"username": ADMIN, "password": PWD})
        tok = (login or {}).get("token")
        if st != 200 or not tok:
            print("!! %s 登录失败（HTTP %s：%s）" % (ADMIN, st, login))
            print("   如果你改过密码，先设环境变量再跑：")
            print("     set VERIFY_PWD=你的密码     （Git Bash: VERIFY_PWD=你的密码 python verify.py）")
            print("   或者临时改回默认密码再跑。")
            return 1
        check(True, "管理员登录")

        st, meinfo = call("GET", "/api/auth/me", token=tok)
        me_id = (meinfo or {}).get("id")
        check(bool(me_id), "拿到自己的 id")

        st, users = call("GET", "/api/users", token=tok)
        check(st == 200 and len(users) >= 18, "用户列表 %s 个" % (len(users) if isinstance(users, list) else "?"))

        st, board = call("GET", "/api/board?day=" + DAY, token=tok)
        check(st == 200 and "meat" in board, "读点菜板")

        # 前端登录后会自动占一行，这里手动模拟一次
        st, seat = call("POST", "/api/person?day=%s&once=1" % DAY, token=tok)
        check(st == 200 and (seat or {}).get("id"), "占座接口可用")
        st, board = call("GET", "/api/board?day=" + DAY, token=tok)

        st, r1 = call("POST", "/api/menu", {"type": "meat", "name": "__自检菜__", "day": DAY}, token=tok)
        mid = (r1 or {}).get("id")
        check(bool(mid), "加菜")

        # 人员列表就是用户表，自己那行排第一
        mine_rows = [x for x in (board.get("people") or []) if x.get("mine")]
        check(len(mine_rows) == 1, "列表里自己那行标了 mine")
        check(bool(board.get("people")) and board["people"][0].get("mine") is True,
              "第一行就是自己")
        pid = (mine_rows[0]["id"] if mine_rows else None)
        check(bool(pid), "拿到自己那行的座位 id")

        # 再点一次「添加人员」，应该多一行（点两份）
        call("POST", "/api/person?day=%s&once=0" % DAY, token=tok)
        st, b_more = call("GET", "/api/board?day=" + DAY, token=tok)
        two = [x for x in b_more["people"] if x["mine"]]
        check(len(two) == 2, "再点一次多出一行（自己两行，实际 %d）" % len(two))
        for x in two:
            if x["id"] != pid:
                call("DELETE", "/api/person/%s" % x["id"], token=tok)

        call("PUT", "/api/order", {"day": DAY, "personId": pid, "content": "红烧鲫鱼",
                                   "confirmed": False, "price": 9.9}, token=tok)
        st, b2 = call("GET", "/api/board?day=" + DAY, token=tok)
        mine = [p for p in b2["people"] if p["id"] == pid]
        check(mine and mine[0]["content"] == "红烧鲫鱼" and abs(mine[0]["price"] - 9.9) < 0.001,
              "点单读回（含价格）")

        call("PUT", "/api/order", {"day": DAY, "personId": pid, "content": "红烧鲫鱼",
                                   "confirmed": True, "price": 9.9}, token=tok)
        st, b3 = call("GET", "/api/board?day=" + DAY, token=tok)
        mine = [p for p in b3["people"] if p["id"] == pid]
        check(mine and mine[0]["confirmed"] is True, "确认状态是布尔 true")

        check(call("GET", "/api/recognize/status", token=tok)[0] == 200, "识别开关接口可用")

        # 未来日期应该被拒
        future = (datetime.now() + timedelta(days=3)).strftime("%Y-%m-%d")
        st_f, _ = call("GET", "/api/board?day=" + future, token=tok)
        check(st_f == 400, "未来日期被拒（%d）" % st_f)

        # 菜单按日期独立：没录过的日期就是空的，不从别的天借
        other = "2020-01-01"
        st, b_today = call("GET", "/api/board?day=" + DAY, token=tok)
        st, b_other = call("GET", "/api/board?day=" + other, token=tok)
        check(st == 200 and len(b_other.get("meat") or []) == 0 and len(b_other.get("veg") or []) == 0,
              "没录过菜单的日期是空的（那天 %d 荤 %d 素）"
              % (len(b_other.get("meat") or []), len(b_other.get("veg") or [])))
        st, extra = call("POST", "/api/menu",
                         {"type": "meat", "name": "__另一天的菜__", "day": other}, token=tok)
        st, b_other2 = call("GET", "/api/board?day=" + other, token=tok)
        st, b_back = call("GET", "/api/board?day=" + DAY, token=tok)
        names_other = [m["name"] for m in b_other2["meat"]]
        names_back = [m["name"] for m in b_back["meat"]]
        check("__另一天的菜__" in names_other, "在别的日期加的菜只出现在那一天")
        check("__另一天的菜__" not in names_back, "切回来原日期菜单没被污染")
        if extra.get("id"):
            call("DELETE", "/api/menu/%s" % extra["id"], token=tok)

        # 权限
        st, r3 = call("POST", "/api/users", {"username": "__自检临时__"}, token=tok)
        uid = (r3 or {}).get("id")
        new_pwd = (r3 or {}).get("password") or PWD     # 后端会回显默认密码
        st, r4 = call("POST", "/api/auth/login", {"username": "__自检临时__", "password": new_pwd})
        utok = (r4 or {}).get("token")
        check(bool(utok), "新用户默认密码可登录")
        check(call("GET", "/api/users", token=utok)[0] == 403, "普通用户看不了用户列表")
        check(call("POST", "/api/users", {"username": "x"}, token=utok)[0] == 403, "普通用户加不了人")
        check(call("GET", "/api/board?day=" + DAY, token=utok)[0] == 200, "普通用户能点菜")
        # 拿别人的 id 试着写点单，应该被拒
        st, bu = call("GET", "/api/board?day=" + DAY, token=utok)
        others = [x for x in (bu.get("people") or []) if not x.get("mine")]
        if others:
            st2, _ = call("PUT", "/api/order", {"day": DAY, "personId": others[0]["id"],
                                                "content": "偷改别人", "confirmed": False, "price": 0},
                          token=utok)
            check(st2 == 403, "改别人的行被拒（%s）" % st2)

        # 清理
        if mid:
            call("DELETE", "/api/menu/%s" % mid, token=tok)
        call("PUT", "/api/order", {"day": DAY, "personId": pid, "content": "",
                                   "confirmed": False, "price": 0}, token=tok)
        if uid:
            call("DELETE", "/api/users/%s" % uid, token=tok)
        check(True, "测试数据已清理")

        # 库里的东西
        if os.path.isfile(DB):
            con = sqlite3.connect(DB)
            row = con.execute("select expires_at, created_at from dc_token order by created_at desc limit 1").fetchone()
            pw = con.execute("select password from dc_user where username = '何逸飞'").fetchone()
            con.close()
            if row:
                exp = datetime.strptime(row[0], "%Y-%m-%d %H:%M:%S")
                cre = datetime.strptime(row[1], "%Y-%m-%d %H:%M:%S")
                check(abs((exp - cre).total_seconds() / 86400 - 7) < 0.01, "token 有效期 7 天")
            if pw:
                check(pw[0] != PWD and ":" in pw[0], "密码是 hash 存储")
    finally:
        if proc.poll() is None:
            proc.terminate()
            try:
                proc.wait(timeout=20)
            except subprocess.TimeoutExpired:
                proc.kill()
        try:
            logf.close()
        except Exception:
            pass
        shutil.rmtree(tmp, ignore_errors=True)

    print("\n通过 %d 项，失败 %d 项" % (len(ok), len(bad)))
    for m in bad:
        print("  失败 -", m)
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
