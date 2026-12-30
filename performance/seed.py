"""Build the fictional MySQL fixture in an empty, local schema only."""
import base64
import hashlib
import os
import secrets
from datetime import datetime, timedelta, timezone

import pymysql

SHANGHAI = timezone(timedelta(hours=8))


def connect():
    name = os.environ["DB_NAME"]
    if not name.startswith("eldercare_lab_") or not name.replace("_", "").isalnum():
        raise ValueError("Use a dedicated eldercare_lab_ schema")
    return pymysql.connect(host="127.0.0.1", port=int(os.environ["DB_PORT"]),
                           database=name, user=os.environ["DB_USER"], password=os.environ["DB_PASSWORD"],
                           charset="utf8mb4", autocommit=True)


def credential(password):
    salt = secrets.token_bytes(16)
    key = hashlib.pbkdf2_hmac("sha256", password.encode(), salt, 100000, 32)
    return "pbkdf2$100000$" + "$".join(base64.b64encode(x).decode() for x in (salt, key))


def accounts(password):
    for role, prefix, label, base, count in [
        ("ADMIN", "admin", "管理员", 0, 1), ("DOCTOR", "doctor", "医生", 100, 10),
        ("ELDER", "elder", "老人", 1000, 200), ("FAMILY", "family", "家属", 2000, 300)
    ]:
        for n in range(1, count + 1):
            uid = base + n
            yield (uid, f"lab_{prefix}{n:03}", credential(password), f"演示{label}{n:03}",
                   f"1390000{uid:04}", role)


def measurements(i, today):
    elder = 1001 + i
    for delta in range(300):
        for k, (kind, unit) in enumerate([("BLOOD_PRESSURE", "mmHg"), ("BLOOD_GLUCOSE", "mmol/L"),
                                          ("HEART_RATE", "次/分"), ("WEIGHT", "kg"), ("SPO2", "%")]):
            t = i * 17 + delta * 7 + k * 31
            high = t % 19 == 0
            low = t % 37 == 0 and not high
            source, recorder = [("SELF", elder), ("FAMILY", 2001 + i),
                                ("DOCTOR", 101 + i % 10), ("DEVICE", None)][(delta + i + k) % 4]
            device = f"band-{i+1:03}" if source == "DEVICE" else None
            date = today - timedelta(days=delta)
            when = datetime.combine(date, datetime.min.time()).replace(
                hour=([7, 13, 19][t % 3] if delta else 0), minute=(k * 7 if delta else 0))
            sys = dia = value = components = detail = None
            if k == 0:
                sys, dia = 112 + t % 24, 68 + t % 19
                if high:
                    sys, components, detail = 151, "SYSTOLIC", "收缩压偏高（录入时范围 90～140）"
                    if t % 2 == 0:
                        dia, components = 96, "SYSTOLIC,DIASTOLIC"
                        detail += "；舒张压偏高（录入时范围 60～90）"
                elif low:
                    dia, components, detail = 55, "DIASTOLIC", "舒张压偏低（录入时范围 60～90）"
            else:
                name, normal, lower, upper, below, above = [
                    ("血糖", (43 + t % 17) / 10, 3.9, 6.1, 3.5, 7.2),
                    ("心率", 65 + t % 31, 60, 100, 55, 114),
                    ("体重", (550 + i % 190 + delta % 13) / 10, 30, 150, 29, 152),
                    ("血氧", 95 + t % 6, 95, 100, 91, None)
                ][k - 1]
                if k == 4:
                    low, high = low or high, False
                value = above if high else below if low else normal
                if high or low:
                    components = "SINGLE"
                    detail = name + ("偏高" if high else "偏低") + f"（录入时范围 {lower}～{upper}）"
            yield (elder, kind, sys, dia, value, unit, when, source, recorder, device, int(bool(components)),
                   components, detail, when)


def seed():
    password = os.environ["DEMO_PASSWORD"]
    if len(password) < 8:
        raise ValueError("Supply a disposable demo password of at least eight characters")
    today = datetime.now(SHANGHAI).date()
    with connect() as db, db.cursor() as cur:
        for table in ("user_account", "health_record", "health_device", "health_profile", "announcement"):
            cur.execute(f"SELECT 1 FROM {table} LIMIT 1")
            if cur.fetchone():
                raise RuntimeError("Refusing to overwrite data in " + table)
        db.begin()
        cur.executemany("INSERT INTO user_account(id,username,password_hash,real_name,phone,role) "
                        "VALUES(%s,%s,%s,%s,%s,%s)", list(accounts(password)))
        cur.executemany("INSERT INTO doctor_elder_relation(doctor_id,elderly_id,created_by) VALUES(%s,%s,1)",
                        [(101+i%10, 1001+i) for i in range(200)])
        cur.executemany("INSERT INTO family_elder_relation(family_id,elderly_id,created_by) VALUES(%s,%s,1)",
                        [(2001+i, 1001+i%200) for i in range(300)])
        cur.executemany("INSERT INTO health_profile(elderly_id,gender,birth_date,medical_history,updated_by) "
                        "VALUES(%s,%s,%s,%s,%s)", [(1001+i, ["FEMALE","MALE"][i%2],
                        f"{1940+i%21}-06-15", "虚构演示档案", 101+i%10) for i in range(200)])
        cur.executemany("INSERT INTO health_device(device_id,elderly_id,token_hash) VALUES(%s,%s,SHA2(%s,256))",
                        [(f"band-{i+1:03}", 1001+i, f"lab-only-band-{i+1:03}") for i in range(200)])
        cur.executemany("INSERT INTO announcement(title,content,category,status,author_id,publish_time) "
                        "VALUES(%s,%s,%s,'PUBLISHED',1,NOW())", [
                            ("社区活动通知", "演示活动将在社区活动室举行。", "NOTICE"),
                            ("健康记录小提示", "记录测量时间和单位，便于回顾变化。", "KNOWLEDGE")])
        db.commit()
        for i in range(200):
            db.begin()
            cur.executemany("INSERT INTO health_record(elderly_id,indicator_type,systolic,diastolic,value_num,"
                            "unit,measured_at,source,recorder_id,device_id,is_abnormal,abnormal_components,"
                            "abnormal_details,created_at) VALUES(" + ",".join(["%s"]*14) + ")",
                            list(measurements(i, today)))
            cur.execute("INSERT INTO health_alert(record_id,elderly_id,indicator_type,abnormal_components,created_at) "
                        "SELECT id,elderly_id,indicator_type,abnormal_components,measured_at FROM health_record "
                        "WHERE elderly_id=%s AND is_abnormal=1", (1001+i,))
            db.commit()
            if (i+1) % 50 == 0:
                print((i+1)*1500, "records", flush=True)
        cur.execute("SELECT COUNT(*),SUM(is_abnormal),(SELECT COUNT(*) FROM health_alert) FROM health_record")
        count, abnormal, alerts = cur.fetchone()
        if count != 300000 or abnormal != alerts:
            raise RuntimeError("Fixture totals do not match")
        print(today, count, alerts)


if __name__ == "__main__":
    seed()
