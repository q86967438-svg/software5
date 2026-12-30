"""Start the existing Windows lab on loopback. The MySQL data directory is never initialized here."""
import json
import os
from pathlib import Path
import socket
import subprocess
import sys
import time
import urllib.request

PROJECT = Path(__file__).resolve().parents[1]
LAB = PROJECT.parent
MYSQL = LAB / "mysql-8.4.10-winx64"
JAR = PROJECT / "backend/target/eldercare-0.1.0.jar"
BASE = "http://127.0.0.1:18096"
HTTP = urllib.request.build_opener(urllib.request.ProxyHandler({}))


def wait_for(process, probe):
    for _ in range(90):
        if process.poll() is not None:
            raise RuntimeError("服务提前退出，请检查端口和运行环境")
        try:
            if probe():
                return
        except OSError:
            pass
        time.sleep(0.5)
    raise TimeoutError("服务启动超时")


def main():
    if sys.platform != "win32":
        raise RuntimeError("本启动器仅适用于已准备好的 Windows 本机环境")
    config = json.loads((LAB / "lab-local.json").read_text(encoding="utf-8-sig"))
    root = json.loads((LAB / "lab-maintenance.json").read_text(encoding="utf-8-sig"))["mysqlRoot"]
    if not all(f.exists() for f in (JAR, PROJECT/"frontend/dist/index.html", MYSQL/"labdata/mysql")):
        raise RuntimeError("缺少本地数据库或构建产物。请先检查目录，勿重新初始化已有数据库。")
    for port in (13306, 18096):
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", port))
    drive = next(x+":" for x in "XYZWVUTSRQP" if not os.path.exists(x+":/"))
    subprocess.run(["subst", drive, str(MYSQL)], check=True)
    sql = app = None
    child = dict(creationflags=subprocess.CREATE_NO_WINDOW)
    try:
        sql = subprocess.Popen([drive+"/bin/mysqld.exe", "--no-defaults", "--basedir="+drive+"/",
                                "--datadir="+drive+"/labdata", "--bind-address=127.0.0.1", "--port=13306",
                                "--mysqlx=OFF", "--innodb-buffer-pool-size=512M", "--max-connections=260",
                                "--console"], cwd=drive+"/", **child)
        admin = [drive+"/bin/mysqladmin.exe","--no-defaults","-h","127.0.0.1","-P13306","-uroot"]
        admin_env = dict(os.environ, MYSQL_PWD=root)
        wait_for(sql, lambda: subprocess.run(admin+["ping"], env=admin_env, capture_output=True, **child).returncode == 0)
        env = dict(os.environ, SPRING_PROFILES_ACTIVE="mysql", SERVER_ADDRESS="127.0.0.1", SERVER_PORT="18096",
                   DB_HOST="127.0.0.1", DB_PORT="13306", DB_USER=config["DB_USER"],
                   DB_PASSWORD=config["DB_PASSWORD"], DB_NAME="eldercare_lab_demo")
        app = subprocess.Popen(["java","-Xmx1024m","-jar",str(JAR),
                                "--spring.web.resources.static-locations=file:./frontend/dist/",
                                "--logging.level.root=WARN"], cwd=PROJECT, env=env, **child)
        wait_for(app, lambda: b'id="app"' in HTTP.open(BASE+"/",timeout=3).read())
        req = urllib.request.Request(BASE+"/api/user/auth/login", headers={"Content-Type":"application/json"},
                data=json.dumps(dict(username="lab_doctor001",password=config["DEMO_PASSWORD"])).encode())
        token = json.load(HTTP.open(req,timeout=10))["data"]["accessToken"]
        headers = {"Authorization": "Bearer "+token}
        demo = json.load(HTTP.open(urllib.request.Request(BASE+"/api/analysis/reports/1",headers=headers),timeout=10))
        if demo["data"]["status"] != "PUBLISHED":
            raise RuntimeError("报告验证未通过")
        HTTP.open(urllib.request.Request(BASE+"/api/user/auth/logout",headers=headers,data=b""), timeout=10).close()
        print("演示已就绪", BASE, "按 Ctrl+C 关闭。", flush=True)
        if "--check" not in sys.argv:
            while app.poll() is None and sql.poll() is None:
                time.sleep(1)
    except KeyboardInterrupt:
        pass
    finally:
        if app and app.poll() is None:
            app.terminate()
            app.wait(15)
        if sql and sql.poll() is None:
            subprocess.run(admin+["shutdown"], env=admin_env, check=True, **child)
            sql.wait(45)
        subprocess.run(["subst",drive,"/D"],check=True)


if __name__ == "__main__":
    main()
