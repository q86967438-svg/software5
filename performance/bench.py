"""Run the lab's local JMeter acceptance cases; retain only sample metadata."""
import csv
import json
import math
import os
import subprocess
import sys
from collections import Counter
from datetime import timedelta
from pathlib import Path
from statistics import mean

import requests
from seed import connect

PORT = int(os.environ.get("SERVER_PORT", 18095))
BASE = f"http://127.0.0.1:{PORT}/api"

HERE = Path(__file__).resolve().parent
OUTPUT = Path(os.environ.get("LAB_RESULTS", HERE.parent / ".runtime" / "results"))
client = requests.Session()
client.trust_env = False


def api(path, body=None, method=None):
    res = client.request(method or ("GET" if body is None else "POST"), BASE + path, json=body, timeout=45)
    res.raise_for_status()
    data = res.json()
    if data["code"] != 0:
        raise RuntimeError(data["message"])
    return data["data"]


def login():
    result = api("/user/auth/login", {"username": "lab_doctor001", "password": os.environ["DEMO_PASSWORD"]})
    client.headers["Authorization"] = "Bearer " + result["accessToken"]


def report(days, publish, today):
    path = "/analysis/reports"
    info = api(path, {"elderlyId": 1001, "periodStart": str(today - timedelta(days=days-1)),
                      "periodEnd": str(today)})
    rid = info["reportId"]
    if publish:
        api(f"{path}/{rid}", {"version": 0, "advice": "演示报告，请核对记录与测量时间。"}, "PUT")
        api(f"{path}/{rid}/publish", {"version": 1})
    return rid


def target(case, users):
    if case == "P01":  # Three recipients
        rid = report(7, True, TODAY)
        return "POST", f"/analysis/reports/{rid}/push", {"receiverIds": [1001, 2001, 2201]}, rid
    if case == "P02":
        # Ten device timestamps, half abnormal. All duplicates must reuse the slot's original ID.
        prefix = f"{TODAY - timedelta(days=1)}T10:{users//10:02}:"
        return "POST", "/health/device/reports", {
            "elderlyId": 1011, "deviceId": "band-011", "deviceToken": "lab-only-band-011",
            "indicatorType": "HEART_RATE", "measuredAt": prefix+"0SLOT", "valueNum": "HEARTVALUE"}, prefix
    if case == "P03":
        rid = report(7, False, TODAY)
        return "PUT", f"/analysis/reports/{rid}", {"version": 0, "advice": "草稿并发验收"}, rid
    if case == "P04":
        return "GET", (f"/health/elders/1001/records?startDate={TODAY-timedelta(days=29)}"
                       f"&endDate={TODAY}&page=1&size=10"), None, None
    if case == "P05":
        return "GET", (f"/analysis/trends?elderlyId=1001&startDate={TODAY-timedelta(days=89)}"
                       f"&endDate={TODAY}&granularity=DAY"), None, None
    if case == "P07":
        return "POST", "/health/elders/1021/records", {
            "indicatorType": "HEART_RATE", "measuredAt": str(TODAY-timedelta(days=1))+"T12:34:56",
            "valueNum": 74}, None
    raise ValueError(case)


def query(sql, *args):
    with connect() as db, db.cursor() as cur:
        cur.execute(sql, args)
        return cur.fetchall()


def check(case, key, rows, codes):
    if case == "P01":
        counts = query("SELECT COUNT(*),COUNT(DISTINCT p.receiver_id),COUNT(n.id),COUNT(DISTINCT n.id) "
                       "FROM analysis_report_push p LEFT JOIN report_notice n ON n.push_record_id=p.id "
                       "AND n.receiver_id=p.receiver_id AND n.report_id=p.report_id AND n.send_status='SENT' "
                       "WHERE p.report_id=%s AND p.push_status='SENT'", key)[0]
        return counts == (3,3,3,3), counts
    if case == "P02":
        saved = query("SELECT SECOND(r.measured_at),r.id,r.is_abnormal,COUNT(a.id) FROM health_record r "
                      "LEFT JOIN health_alert a ON a.record_id=r.id WHERE r.device_id='band-011' "
                      "AND r.measured_at BETWEEN %s AND %s GROUP BY r.id", key+"00",key+"09")
        valid = {f"P02-{slot}-{rid}" for slot,rid,flag,alerts in saved if flag == alerts == int(slot%2 == 0)}
        return len(saved) == len(valid) == 10 and all(r["label"] in valid for r in rows), (
            len(saved), sum(r[3] for r in saved), len(valid))
    if case == "P03":
        version = query("SELECT version FROM analysis_report WHERE report_id=%s", key)[0][0]
        return version == 1 and codes == {"200":1, "409":len(rows)-1}, version
    if case == "P07":
        delta = written() - key
        return delta == len(rows), delta
    return True, "-"


def written():
    return query("SELECT COUNT(*) FROM health_record WHERE elderly_id=1021")[0][0]


def run(case, users, loops, tag):
    out = OUTPUT / f"{tag}-{case}-{users}.jtl"
    if out.exists():
        raise FileExistsError(out)
    method, path, body, key = target(case, users)
    if case == "P02" and query("SELECT id FROM health_record WHERE device_id='band-011' "
                               "AND measured_at BETWEEN %s AND %s", key+"00", key+"09"):
        raise RuntimeError("Use a fresh fixture for device consistency tests")
    if case in ("P04", "P05", "P07"):
        for _ in range(12):
            api(path, body)
    if case == "P07":
        key = written()
    payload = json.dumps(body, ensure_ascii=False).replace('"HEARTVALUE"', 'HEARTVALUE') if body else ' '
    env = dict(os.environ, LAB_BODY=payload, LAB_PATH="/api"+path,
               LAB_AUTH=("Device" if case == "P02" else client.headers["Authorization"]))
    jmeter = Path(os.environ["JMETER_HOME"]) / "bin" / "ApacheJMeter.jar"
    cmd = ["java", "-Xms128m", "-Xmx650m", "-jar", str(jmeter), "-n", "-t", str(HERE/"local.jmx"),
           "-l", str(out), "-j", str(out.with_suffix(".log")), f"-Jusers={users}", f"-Jloops={loops}",
           f"-Jcase={case}", f"-Jmethod={method}", f"-Jport={PORT}", "-Jhttpclient4.retrycount=0"]
    result = subprocess.run(cmd, env=env, capture_output=True, timeout=240)
    if result.returncode or not out.exists():
        raise RuntimeError(result.stdout[-600:], result.stderr[-300:])
    with out.open(encoding="utf-8-sig") as file:
        rows = list(csv.DictReader(file))
    if len(rows) != users * loops:
        raise RuntimeError(f"Expected {users*loops} samples, got {len(rows)}")
    elapsed = sorted(int(row["elapsed"]) for row in rows)
    duration = max(int(r["timeStamp"])+int(r["elapsed"]) for r in rows)-min(int(r["timeStamp"]) for r in rows)
    codes = Counter(r["responseCode"] for r in rows)
    errors = sum(r["success"] != "true" and not (case=="P03" and r["responseCode"]=="409") for r in rows)
    ok, facts = check(case, key, rows, codes)
    n = len(rows)
    print(tag, case, users, n, round(mean(elapsed),2), elapsed[math.ceil(.90*n)-1],
          round(n*1000/max(1,duration),2), errors, dict(codes), facts, "OK" if ok and not errors else "FAIL", flush=True)
    return ok and not errors


def fixture_date():
    return query("SELECT DATE(MAX(measured_at)) FROM health_record WHERE elderly_id=1001")[0][0]


if __name__ == "__main__":
    if not os.environ["DB_NAME"].startswith("eldercare_lab_perf"):
        raise ValueError("Use a separate performance fixture")
    OUTPUT.mkdir(parents=True, exist_ok=True)
    TODAY = fixture_date()
    login()
    tag, *cases = sys.argv[1:]
    passed = True
    for case in cases:
        for n in ([50,100,200] if case in ("P01","P02","P03") else [50,100]):
            passed &= run(case, n, 1 if case in ("P01","P02","P03") else 5, tag)
    sys.exit(0 if passed else 1)
