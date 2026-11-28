#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
万年历服务端 API（零第三方依赖，Python 3.8+）

功能
  · 注册 / 登录（手机号 + 密码，PBKDF2-SHA256 加盐哈希）
  · Token 鉴权（HMAC-SHA256 签名的 JWT 风格 token，30 天有效）
  · 日程 CRUD（登录后云端同步；未登录时客户端仅本地）

设计约束
  · **只用标准库**：目标服务器可能没有 pip / 无法编译原生依赖，
    单文件 + SQLite 即可部署（`python3 app.py` 或 systemd）。
  · 所有数据落在 `--db` 指定的 SQLite 文件里；备份只需拷该文件。
  · 请求体上限 64 KB，登录失败按 IP 限流。

接口
  GET    /api/v1/health                    健康检查
  POST   /api/v1/auth/register             注册
  POST   /api/v1/auth/login                登录
  GET    /api/v1/auth/me                   当前用户（Bearer）
  GET    /api/v1/schedules?from=&to=       日程列表（Bearer）
  POST   /api/v1/schedules                 新建日程（Bearer）
  PUT    /api/v1/schedules/<id>            更新日程（Bearer）
  DELETE /api/v1/schedules/<id>            删除日程（Bearer）
  POST   /api/v1/schedules/sync            批量同步（Bearer，客户端为主）

运行
  python3 app.py --host 0.0.0.0 --port 8080 --db /var/lib/wanlianli/wanlianli.db
"""

import argparse
import base64
import hashlib
import hmac
import json
import os
import re
import secrets
import sqlite3
import sys
import threading
import time
import urllib.parse
import socketserver
from http.server import BaseHTTPRequestHandler, HTTPServer
from typing import Dict, List, Optional, Tuple

# --------------------------------------------------------------------------- 配置

PHONE_RE = re.compile(r"^1[3-9]\d{9}$")
MIN_PASSWORD = 6
MAX_BODY = 64 * 1024
TOKEN_TTL = 30 * 24 * 3600
PBKDF2_ROUNDS = 120_000

DEFAULT_DB = os.environ.get("WANLIANLI_DB", "wanlianli.db")
SECRET = os.environ.get("WANLIANLI_SECRET", "")


class Config:
    def __init__(self, db_path: str, secret: str):
        self.db_path = db_path
        self.secret = secret


# --------------------------------------------------------------------------- 数据库

SCHEMA = """
CREATE TABLE IF NOT EXISTS users (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    phone       TEXT NOT NULL UNIQUE,
    nickname    TEXT NOT NULL DEFAULT '',
    pwd_hash    TEXT NOT NULL,
    pwd_salt    TEXT NOT NULL,
    created_at  INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS schedules (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id     INTEGER NOT NULL,
    uid         TEXT NOT NULL,              -- 客户端生成的稳定 ID（同步用）
    title       TEXT NOT NULL,
    date        TEXT NOT NULL,              -- yyyy-MM-dd
    time        TEXT NOT NULL DEFAULT '',   -- HH:mm，空表示全天
    note        TEXT NOT NULL DEFAULT '',
    remind      INTEGER NOT NULL DEFAULT 0,
    deleted     INTEGER NOT NULL DEFAULT 0,
    updated_at  INTEGER NOT NULL,
    UNIQUE (user_id, uid)
);

CREATE INDEX IF NOT EXISTS idx_schedules_user_date ON schedules (user_id, date);
"""


def open_db(path: str) -> sqlite3.Connection:
    conn = sqlite3.connect(path, check_same_thread=False)
    conn.execute("PRAGMA journal_mode=WAL")
    conn.execute("PRAGMA foreign_keys=ON")
    conn.executescript(SCHEMA)
    return conn


_db_lock = threading.Lock()


# --------------------------------------------------------------------------- 密码与 token

def hash_password(password: str, salt: Optional[str] = None) -> Tuple[str, str]:
    salt = salt or secrets.token_hex(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode(), bytes.fromhex(salt), PBKDF2_ROUNDS)
    return digest.hex(), salt


def verify_password(password: str, pwd_hash: str, salt: str) -> bool:
    candidate, _ = hash_password(password, salt)
    return hmac.compare_digest(candidate, pwd_hash)


def b64url(raw: bytes) -> str:
    return base64.urlsafe_b64encode(raw).decode().rstrip("=")


def b64url_decode(text: str) -> bytes:
    return base64.urlsafe_b64decode(text + "=" * (-len(text) % 4))


def sign_token(user_id: int, phone: str, secret: str, now: Optional[int] = None) -> str:
    issued = int(now if now is not None else time.time())
    payload = json.dumps({"uid": user_id, "phone": phone, "iat": issued, "exp": issued + TOKEN_TTL},
                         separators=(",", ":")).encode()
    body = b64url(payload)
    sig = hmac.new(secret.encode(), body.encode(), hashlib.sha256).digest()
    return f"{body}.{b64url(sig)}"


def verify_token(token: str, secret: str, now: Optional[int] = None) -> Optional[dict]:
    try:
        body, sig = token.split(".", 1)
    except ValueError:
        return None
    expected = b64url(hmac.new(secret.encode(), body.encode(), hashlib.sha256).digest())
    if not hmac.compare_digest(sig, expected):
        return None
    try:
        payload = json.loads(b64url_decode(body))
    except Exception:
        return None
    if int(payload.get("exp", 0)) < (now if now is not None else time.time()):
        return None
    return payload


# --------------------------------------------------------------------------- 限流

class RateLimiter:
    """极简固定窗口限流：同一 key 在 window 秒内最多 limit 次。"""

    def __init__(self, limit: int = 20, window: int = 60):
        self.limit = limit
        self.window = window
        self.hits: dict[str, list[float]] = {}
        self.lock = threading.Lock()

    def allow(self, key: str) -> bool:
        now = time.time()
        with self.lock:
            stamps = [t for t in self.hits.get(key, []) if now - t < self.window]
            if len(stamps) >= self.limit:
                self.hits[key] = stamps
                return False
            stamps.append(now)
            self.hits[key] = stamps
            return True


# --------------------------------------------------------------------------- 业务层

class ApiError(Exception):
    def __init__(self, status: int, message: str, code: str = "error"):
        super().__init__(message)
        self.status = status
        self.message = message
        self.code = code


def clean_str(value, field: str, max_len: int, required: bool = False) -> str:
    if value is None:
        value = ""
    if not isinstance(value, str):
        raise ApiError(400, f"{field} 必须是字符串", "invalid_param")
    value = value.strip()
    if required and not value:
        raise ApiError(400, f"{field} 不能为空", "invalid_param")
    if len(value) > max_len:
        raise ApiError(400, f"{field} 过长（最多 {max_len} 字）", "invalid_param")
    return value


def clean_date(value) -> str:
    text = clean_str(value, "date", 10, required=True)
    try:
        time.strptime(text, "%Y-%m-%d")
    except ValueError:
        raise ApiError(400, "date 需为 yyyy-MM-dd", "invalid_param")
    return text


def clean_time(value) -> str:
    text = clean_str(value, "time", 5)
    if not text:
        return ""
    try:
        time.strptime(text, "%H:%M")
    except ValueError:
        raise ApiError(400, "time 需为 HH:mm", "invalid_param")
    return text


class Service:
    def __init__(self, config: Config):
        self.config = config
        self.db = open_db(config.db_path)

    # ---------------------------------------------------------------- 账号

    def register(self, body: dict) -> dict:
        phone = clean_str(body.get("phone"), "phone", 11, required=True)
        if not PHONE_RE.match(phone):
            raise ApiError(400, "手机号格式不正确", "invalid_phone")
        password = clean_str(body.get("password"), "password", 64, required=True)
        if len(password) < MIN_PASSWORD:
            raise ApiError(400, f"密码至少 {MIN_PASSWORD} 位", "weak_password")
        nickname = clean_str(body.get("nickname"), "nickname", 20) or f"用户{phone[-4:]}"

        pwd_hash, salt = hash_password(password)
        with _db_lock:
            try:
                cur = self.db.execute(
                    "INSERT INTO users (phone, nickname, pwd_hash, pwd_salt, created_at) VALUES (?,?,?,?,?)",
                    (phone, nickname, pwd_hash, salt, int(time.time())),
                )
                self.db.commit()
            except sqlite3.IntegrityError:
                raise ApiError(409, "该手机号已注册", "phone_exists")
        user_id = cur.lastrowid
        return self._auth_payload(user_id, phone, nickname)

    def login(self, body: dict) -> dict:
        phone = clean_str(body.get("phone"), "phone", 11, required=True)
        password = clean_str(body.get("password"), "password", 64, required=True)
        with _db_lock:
            row = self.db.execute(
                "SELECT id, phone, nickname, pwd_hash, pwd_salt FROM users WHERE phone=?", (phone,)
            ).fetchone()
        if not row or not verify_password(password, row[3], row[4]):
            raise ApiError(401, "手机号或密码不正确", "bad_credentials")
        return self._auth_payload(row[0], row[1], row[2])

    def me(self, user_id: int) -> dict:
        with _db_lock:
            row = self.db.execute("SELECT id, phone, nickname, created_at FROM users WHERE id=?",
                                  (user_id,)).fetchone()
        if not row:
            raise ApiError(401, "用户不存在", "unauthorized")
        return {"id": row[0], "phone": row[1], "nickname": row[2], "createdAt": row[3]}

    def _auth_payload(self, user_id: int, phone: str, nickname: str) -> dict:
        return {
            "token": sign_token(user_id, phone, self.config.secret),
            "expiresIn": TOKEN_TTL,
            "user": {"id": user_id, "phone": phone, "nickname": nickname},
        }

    # ---------------------------------------------------------------- 日程

    def list_schedules(self, user_id: int, date_from: str, date_to: str) -> List[dict]:
        sql = ("SELECT uid, title, date, time, note, remind, updated_at FROM schedules "
               "WHERE user_id=? AND deleted=0")
        args: List[str] = [user_id]
        if date_from:
            sql += " AND date >= ?"
            args.append(date_from)
        if date_to:
            sql += " AND date <= ?"
            args.append(date_to)
        sql += " ORDER BY date, time, id"
        with _db_lock:
            rows = self.db.execute(sql, args).fetchall()
        return [self._schedule_row(r) for r in rows]

    def upsert_schedule(self, user_id: int, body: dict, uid: Optional[str] = None) -> dict:
        uid = clean_str(uid or body.get("uid"), "uid", 64, required=True)
        title = clean_str(body.get("title"), "title", 60, required=True)
        date = clean_date(body.get("date"))
        when = clean_time(body.get("time"))
        note = clean_str(body.get("note"), "note", 500)
        remind = 1 if body.get("remind") in (1, True, "1", "true") else 0
        updated = int(body.get("updatedAt") or time.time() * 1000)

        with _db_lock:
            existing = self.db.execute(
                "SELECT updated_at, deleted FROM schedules WHERE user_id=? AND uid=?", (user_id, uid)
            ).fetchone()
            # 客户端较旧的数据不覆盖云端（避免多端同时编辑互相回滚）
            if existing and existing[0] > updated and not existing[1]:
                row = self.db.execute(
                    "SELECT uid, title, date, time, note, remind, updated_at FROM schedules "
                    "WHERE user_id=? AND uid=?", (user_id, uid)
                ).fetchone()
                return dict(self._schedule_row(row), conflict=True)
            if existing:
                self.db.execute(
                    """UPDATE schedules SET title=?, date=?, time=?, note=?, remind=?,
                       deleted=0, updated_at=? WHERE user_id=? AND uid=?""",
                    (title, date, when, note, remind, updated, user_id, uid),
                )
            else:
                self.db.execute(
                    """INSERT INTO schedules (user_id, uid, title, date, time, note, remind, deleted, updated_at)
                       VALUES (?,?,?,?,?,?,?,0,?)""",
                    (user_id, uid, title, date, when, note, remind, updated),
                )
            self.db.commit()
            row = self.db.execute(
                "SELECT uid, title, date, time, note, remind, updated_at FROM schedules "
                "WHERE user_id=? AND uid=?", (user_id, uid)
            ).fetchone()
        return self._schedule_row(row)

    def delete_schedule(self, user_id: int, uid: str) -> dict:
        with _db_lock:
            self.db.execute(
                "UPDATE schedules SET deleted=1, updated_at=? WHERE user_id=? AND uid=?",
                (int(time.time() * 1000), user_id, uid),
            )
            self.db.commit()
        return {"uid": uid, "deleted": True}

    def sync(self, user_id: int, body: dict) -> dict:
        """批量推送客户端变更，返回服务端全量（简单双向同步）。"""
        items = body.get("items")
        if not isinstance(items, list):
            raise ApiError(400, "items 必须是数组", "invalid_param")
        if len(items) > 500:
            raise ApiError(400, "单次同步最多 500 条", "too_many")
        for item in items:
            if not isinstance(item, dict):
                continue
            uid = clean_str(item.get("uid"), "uid", 64)
            if not uid:
                continue
            if item.get("deleted"):
                self.delete_schedule(user_id, uid)
            else:
                self.upsert_schedule(user_id, item, uid)
        since = clean_str(body.get("since"), "since", 20)
        date_from = clean_str(body.get("from"), "from", 10)
        date_to = clean_str(body.get("to"), "to", 10)
        return {"items": self.list_schedules(user_id, date_from, date_to),
                "serverTime": int(time.time() * 1000), "since": since}

    @staticmethod
    def _schedule_row(row) -> dict:
        return {
            "uid": row[0], "title": row[1], "date": row[2], "time": row[3],
            "note": row[4], "remind": bool(row[5]), "updatedAt": row[6],
        }


# --------------------------------------------------------------------------- HTTP 层

class Handler(BaseHTTPRequestHandler):
    server_version = "WanLianLiAPI/1.0"
    service: Service = None  # type: ignore
    limiter = RateLimiter(limit=30, window=60)

    # ------------------------------------------------------------ 工具

    def log_message(self, fmt, *args):
        sys.stderr.write("%s - %s\n" % (self.address_string(), fmt % args))

    def _send(self, status: int, payload: dict):
        body = json.dumps(payload, ensure_ascii=False).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "Content-Type, Authorization")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS")
        self.end_headers()
        self.wfile.write(body)

    def _ok(self, data):
        self._send(200, {"ok": True, "data": data})

    def _fail(self, err: ApiError):
        self._send(err.status, {"ok": False, "code": err.code, "message": err.message})

    def _read_json(self) -> dict:
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0:
            return {}
        if length > MAX_BODY:
            raise ApiError(413, "请求体过大", "too_large")
        raw = self.rfile.read(length)
        try:
            body = json.loads(raw.decode("utf-8"))
        except Exception:
            raise ApiError(400, "请求体不是合法 JSON", "bad_json")
        if not isinstance(body, dict):
            raise ApiError(400, "请求体必须是 JSON 对象", "bad_json")
        return body

    def _user_id(self) -> int:
        header = self.headers.get("Authorization") or ""
        if not header.startswith("Bearer "):
            raise ApiError(401, "缺少登录凭证", "unauthorized")
        payload = verify_token(header[7:].strip(), self.server.service.config.secret)  # type: ignore
        if not payload:
            raise ApiError(401, "登录已过期，请重新登录", "token_expired")
        return int(payload["uid"])

    def _route(self):
        parsed = urllib.parse.urlparse(self.path)
        return parsed.path.rstrip("/") or "/", urllib.parse.parse_qs(parsed.query)

    # ------------------------------------------------------------ 方法分发

    def do_OPTIONS(self):
        self._send(204, {})

    def do_GET(self):
        self._handle("GET")

    def do_POST(self):
        self._handle("POST")

    def do_PUT(self):
        self._handle("PUT")

    def do_DELETE(self):
        self._handle("DELETE")

    def _handle(self, method: str):
        path, query = self._route()
        svc: Service = self.server.service  # type: ignore
        try:
            if path == "/api/v1/health" and method == "GET":
                return self._ok({"status": "ok", "time": int(time.time())})

            if not self.limiter.allow(self.client_address[0]):
                raise ApiError(429, "请求过于频繁，请稍后再试", "rate_limited")

            if path == "/api/v1/auth/register" and method == "POST":
                return self._ok(svc.register(self._read_json()))

            if path == "/api/v1/auth/login" and method == "POST":
                return self._ok(svc.login(self._read_json()))

            if path == "/api/v1/auth/me" and method == "GET":
                return self._ok(svc.me(self._user_id()))

            if path == "/api/v1/schedules":
                user_id = self._user_id()
                if method == "GET":
                    date_from = (query.get("from") or [""])[0]
                    date_to = (query.get("to") or [""])[0]
                    return self._ok({"items": svc.list_schedules(user_id, date_from, date_to)})
                if method == "POST":
                    return self._ok(svc.upsert_schedule(user_id, self._read_json()))

            if path == "/api/v1/schedules/sync" and method == "POST":
                return self._ok(svc.sync(self._user_id(), self._read_json()))

            if path.startswith("/api/v1/schedules/"):
                uid = urllib.parse.unquote(path.rsplit("/", 1)[-1])
                user_id = self._user_id()
                if method == "PUT":
                    return self._ok(svc.upsert_schedule(user_id, self._read_json(), uid))
                if method == "DELETE":
                    return self._ok(svc.delete_schedule(user_id, uid))

            raise ApiError(404, "接口不存在", "not_found")
        except ApiError as e:
            self._fail(e)
        except BrokenPipeError:
            pass
        except Exception as e:  # 兜底：不把堆栈暴露给客户端
            sys.stderr.write(f"unhandled error: {e!r}\n")
            self._fail(ApiError(500, "服务器内部错误", "internal_error"))


class ThreadingHTTPServer(socketserver.ThreadingMixIn, HTTPServer):
    """Python 3.6 没有 http.server.ThreadingHTTPServer，这里自己拼一个。"""
    daemon_threads = True
    allow_reuse_address = True


def create_server(host: str, port: int, config: Config) -> "ThreadingHTTPServer":
    service = Service(config)
    httpd = ThreadingHTTPServer((host, port), Handler)
    httpd.service = service  # type: ignore
    Handler.service = service
    return httpd


def load_secret(db_path: str) -> str:
    """优先用环境变量；否则在数据库同目录生成并持久化，重启后 token 仍有效。"""
    if SECRET:
        return SECRET
    path = os.path.join(os.path.dirname(os.path.abspath(db_path)) or ".", ".api_secret")
    if os.path.exists(path):
        with open(path, "r", encoding="utf-8") as f:
            return f.read().strip()
    secret = secrets.token_hex(32)
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(secret)
    os.chmod(path, 0o600)
    return secret


def main(argv=None):
    parser = argparse.ArgumentParser(description="万年历服务端 API")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8080)
    parser.add_argument("--db", default=DEFAULT_DB)
    args = parser.parse_args(argv)

    os.makedirs(os.path.dirname(os.path.abspath(args.db)) or ".", exist_ok=True)
    config = Config(args.db, load_secret(args.db))
    httpd = create_server(args.host, args.port, config)
    print(f"万年历 API 已启动: http://{args.host}:{args.port}  db={args.db}", flush=True)
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        print("\n已停止", flush=True)
    finally:
        httpd.server_close()


if __name__ == "__main__":
    main()
