# -*- coding: utf-8 -*-
"""服务端 API 测试（标准库 unittest，不依赖 pytest）。"""
import json
import os
import sys
import tempfile
import threading
import unittest
import urllib.error
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import app  # noqa: E402


class ApiTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.mkdtemp()
        db = os.path.join(cls.tmp, "test.db")
        cls.config = app.Config(db, "test-secret")
        cls.httpd = app.create_server("127.0.0.1", 0, cls.config)
        cls.port = cls.httpd.server_address[1]
        cls.thread = threading.Thread(target=cls.httpd.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.httpd.shutdown()
        cls.httpd.server_close()

    # ------------------------------------------------------------- helpers

    def call(self, method, path, body=None, token=None):
        url = f"http://127.0.0.1:{self.port}{path}"
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(url, data=data, method=method)
        req.add_header("Content-Type", "application/json")
        if token:
            req.add_header("Authorization", f"Bearer {token}")
        try:
            with urllib.request.urlopen(req, timeout=5) as resp:
                return resp.status, json.loads(resp.read().decode())
        except urllib.error.HTTPError as e:
            return e.code, json.loads(e.read().decode())

    # --------------------------------------------------------------- tests

    def test_health(self):
        status, payload = self.call("GET", "/api/v1/health")
        self.assertEqual(status, 200)
        self.assertTrue(payload["ok"])
        self.assertEqual(payload["data"]["status"], "ok")

    def test_register_and_login(self):
        phone = "13800000001"
        status, payload = self.call("POST", "/api/v1/auth/register",
                                    {"phone": phone, "password": "secret123"})
        self.assertEqual(status, 200, payload)
        self.assertTrue(payload["data"]["token"])
        self.assertEqual(payload["data"]["user"]["phone"], phone)

        status, payload = self.call("POST", "/api/v1/auth/login",
                                    {"phone": phone, "password": "secret123"})
        self.assertEqual(status, 200)
        token = payload["data"]["token"]

        status, payload = self.call("GET", "/api/v1/auth/me", token=token)
        self.assertEqual(status, 200)
        self.assertEqual(payload["data"]["phone"], phone)

    def test_register_duplicate(self):
        phone = "13800000002"
        self.call("POST", "/api/v1/auth/register", {"phone": phone, "password": "secret123"})
        status, payload = self.call("POST", "/api/v1/auth/register",
                                    {"phone": phone, "password": "secret123"})
        self.assertEqual(status, 409)
        self.assertEqual(payload["code"], "phone_exists")

    def test_register_validation(self):
        status, payload = self.call("POST", "/api/v1/auth/register",
                                    {"phone": "12345", "password": "secret123"})
        self.assertEqual(status, 400)
        self.assertEqual(payload["code"], "invalid_phone")

        status, payload = self.call("POST", "/api/v1/auth/register",
                                    {"phone": "13800000003", "password": "123"})
        self.assertEqual(status, 400)
        self.assertEqual(payload["code"], "weak_password")

    def test_login_wrong_password(self):
        phone = "13800000004"
        self.call("POST", "/api/v1/auth/register", {"phone": phone, "password": "secret123"})
        status, payload = self.call("POST", "/api/v1/auth/login",
                                    {"phone": phone, "password": "wrong"})
        self.assertEqual(status, 401)
        self.assertEqual(payload["code"], "bad_credentials")

    def test_schedule_crud_and_sync(self):
        phone = "13800000005"
        _, payload = self.call("POST", "/api/v1/auth/register",
                               {"phone": phone, "password": "secret123"})
        token = payload["data"]["token"]

        # 新建
        status, payload = self.call("POST", "/api/v1/schedules", {
            "uid": "c-1", "title": "看牙医", "date": "2026-12-01", "time": "09:30",
            "note": "带医保卡", "remind": True, "updatedAt": 1000,
        }, token=token)
        self.assertEqual(status, 200, payload)
        self.assertEqual(payload["data"]["title"], "看牙医")

        # 列表
        status, payload = self.call("GET", "/api/v1/schedules?from=2026-12-01&to=2026-12-31",
                                    token=token)
        self.assertEqual(status, 200)
        self.assertEqual(len(payload["data"]["items"]), 1)

        # 更新
        status, payload = self.call("PUT", "/api/v1/schedules/c-1", {
            "title": "看牙医（改期）", "date": "2026-12-02", "time": "", "updatedAt": 2000,
        }, token=token)
        self.assertEqual(status, 200)
        self.assertEqual(payload["data"]["date"], "2026-12-02")

        # 旧数据不覆盖新数据
        status, payload = self.call("PUT", "/api/v1/schedules/c-1", {
            "title": "旧标题", "date": "2026-12-03", "updatedAt": 500,
        }, token=token)
        self.assertEqual(status, 200)
        self.assertTrue(payload["data"].get("conflict"))
        self.assertEqual(payload["data"]["title"], "看牙医（改期）")

        # 批量同步
        status, payload = self.call("POST", "/api/v1/schedules/sync", {
            "items": [
                {"uid": "c-2", "title": "开会", "date": "2026-12-05", "updatedAt": 3000},
                {"uid": "c-1", "deleted": True, "updatedAt": 4000},
            ]
        }, token=token)
        self.assertEqual(status, 200)
        items = payload["data"]["items"]
        self.assertEqual([i["uid"] for i in items], ["c-2"])

        # 鉴权失败
        status, payload = self.call("GET", "/api/v1/schedules")
        self.assertEqual(status, 401)

    def test_token_expiry(self):
        token = app.sign_token(1, "13800000009", "test-secret", now=1_600_000_000)
        self.assertIsNone(app.verify_token(token, "test-secret", now=1_600_000_000 + app.TOKEN_TTL + 1))
        self.assertIsNotNone(app.verify_token(token, "test-secret", now=1_600_000_000 + 10))

    def test_password_hash_roundtrip(self):
        h, salt = app.hash_password("secret123")
        self.assertTrue(app.verify_password("secret123", h, salt))
        self.assertFalse(app.verify_password("secret124", h, salt))
        h2, _ = app.hash_password("secret123", salt)
        self.assertEqual(h, h2, "同盐应得到相同哈希（确定性）")

    def test_404(self):
        status, payload = self.call("GET", "/api/v1/nope")
        self.assertEqual(status, 404)


if __name__ == "__main__":
    unittest.main(verbosity=2)
