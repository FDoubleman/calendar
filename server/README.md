# 万年历服务端（自建 · 已部署阿里云）

为「日程安排 + 账号」提供的后端：**零第三方依赖**（Python 标准库 + SQLite），
单文件即可运行，已在阿里云 ECS 上线并通过 HTTPS 全链路验证。

- 线上地址：**https://8-141-101-195.sslip.io/wnl**
- 实例：`i-2zeggymuvqez5enic31n`（cn-beijing，CentOS 7.9，公网 8.141.101.195）
- 进程：systemd `wanlianli-api` → `127.0.0.1:8081`（仅回环，外部只能经 nginx）
- 反向代理：现有 nginx 容器（`playwithlearn-gateway-1`，host 网络）新增 `location /wnl/`
- 数据：`/opt/wanlianli/data/wanlianli.db`（SQLite，WAL）
- 密钥：`WANLIANLI_SECRET`（systemd Environment），用于 Token 签名

## 一、接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/v1/health` | 健康检查（无需鉴权） |
| POST | `/api/v1/auth/register` | 注册：`{phone, password, nickname?}` |
| POST | `/api/v1/auth/login` | 登录：`{phone, password}` → `{token, expiresIn, user}` |
| GET | `/api/v1/auth/me` | 当前用户（Bearer） |
| GET | `/api/v1/schedules?from=&to=` | 日程列表（Bearer） |
| POST | `/api/v1/schedules` | 新建（Bearer） |
| PUT | `/api/v1/schedules/<uid>` | 更新（Bearer） |
| DELETE | `/api/v1/schedules/<uid>` | 软删除（Bearer） |
| POST | `/api/v1/schedules/sync` | 批量同步：`{items:[...]}` → 服务端全量（Bearer） |

响应统一为 `{"ok": true, "data": …}` / `{"ok": false, "code": "...", "message": "..."}`。

### 账号安全
- 密码 **PBKDF2-SHA256 加盐**（120,000 轮），不存明文；
- Token 为 HMAC-SHA256 签名的 JWT 风格串，**30 天**有效，密钥只在服务器；
- 登录/注册按 IP 限流（60 秒 30 次）；请求体上限 64 KB。

### 日程同步策略
- 客户端 **本地优先**：未登录也能用，只落本地 SQLite；
- 登录后双向同步：客户端把本地全量（含软删除）推到 `/sync`，服务端返回合并后的全量；
- 冲突以 `updatedAt` 大者为准；服务端发现收到的更旧时返回 `conflict: true` 与原记录。

## 二、部署（已执行）

```bash
./deploy/deploy.sh            # 上传 app.py + unit，重启并做内外网探活
./deploy/deploy.sh --restart-only
```

脚本用 `~/.local/bin/workbench`（阿里云 Workbench CLI，免密）执行，不需要 SSH 密码。
nginx 侧改动是一次性的（`deploy/nginx-wnl.conf.snippet` 已合并进现有 gateway 配置）：

```bash
docker exec playwithlearn-gateway-1 nginx -t && docker exec playwithlearn-gateway-1 nginx -s reload
```

## 三、本地开发

```bash
python3 app.py --host 127.0.0.1 --port 8080 --db ./dev.db
python3 -m unittest discover -s tests -v     # 9 个用例
```

## 四、线上验证记录（2026-11-28）

```
GET  /wnl/api/v1/health                      → {"ok":true,"data":{"status":"ok"}}
POST /wnl/api/v1/auth/register               → 200，返回 token + user
GET  /wnl/api/v1/auth/me                     → 200，phone 一致
POST /wnl/api/v1/schedules                   → 200，"和风对接评审" 落库
GET  /wnl/api/v1/schedules?from&to           → 200，返回该条
Android 真机登录 → 自动同步拉到该条日程（"我的日程 1"）
Android 真机新建 "DeviceTest" → 服务端列表出现该条（uid 4682fa1c…）
```

## 五、注意

- 当前是 **HTTP 明文 + HTTPS 反代**：客户端必须用 `https://8-141-101-195.sslip.io/wnl`（不是 IP:8081）。
- SQLite 单文件，备份 = `cp wanlianli.db`；并发上限约几十 QPS，个人/小规模够用，上量后换 PostgreSQL。
- 服务器 Python 为 **3.6.8**、SQLite 3.7.17，因此代码刻意避开了 `ThreadingHTTPServer`（3.7+）
  与 `ON CONFLICT DO UPDATE`（SQLite 3.24+），改动前请注意兼容性。
