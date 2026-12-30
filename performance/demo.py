"""Populate demonstration reports and a conversation through the real local API."""
import os

from bench import api, client, fixture_date, login, query, report

if os.environ["DB_NAME"] != "eldercare_lab_demo":
    raise RuntimeError("Requires the dedicated local demonstration database")
if query("SELECT COUNT(*) FROM analysis_report")[0][0] or query("SELECT COUNT(*) FROM chat_message")[0][0]:
    raise RuntimeError("Use a fresh fixture. Existing reports or conversations will not be overwritten.")
login()
if api("/user/auth/me")["id"] != 101:
    raise RuntimeError("Unexpected user")
day = fixture_date()
rid = report(90, True, day)
path = f"/analysis/reports/{rid}"
result = api(path+"/push", {"receiverIds": [1001, 2001, 2201]})
if result["successCount"] != 3:
    raise RuntimeError("Delivery incomplete")
draft = report(30, False, day)
api("/message/conversations/1001/messages", {"msgType":"TEXT", "content":"演示报告已发布，请查看报告通知。"})
for username, allowed in [("lab_family002", False), ("lab_family001", True), ("lab_elder001", True)]:
    auth = api("/user/auth/login", {"username": username, "password": os.environ["DEMO_PASSWORD"]})
    client.headers["Authorization"] = "Bearer " + auth["accessToken"]
    if allowed:
        detail = api(path)
        if detail["status"] != "PUBLISHED" or len(detail["snapshot"]["statistics"]) != 6:
            raise RuntimeError("Incomplete report snapshot")
    else:
        from bench import BASE
        if client.get(BASE + path, timeout=10).status_code != 403:
            raise RuntimeError("Unrelated family should be denied")
api("/message/conversations/101/messages", {"msgType":"TEXT", "content":"已收到，谢谢。"})
login()
size = query("SELECT OCTET_LENGTH(stat_snapshot) FROM analysis_report WHERE report_id=%s", rid)[0][0]
print("fixture date", day, "published", rid, "snapshot bytes", size, "draft", draft, "notifications", 3)
