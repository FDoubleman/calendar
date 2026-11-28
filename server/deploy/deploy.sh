#!/usr/bin/env bash
# 一键部署/更新「万年历」服务端到阿里云 ECS（走 workbench 免密通道）
#
# 用法：  ./deploy/deploy.sh [--restart-only]
# 依赖：  ~/.local/bin/workbench（阿里云 Workbench CLI，已配置凭据）
set -euo pipefail

INSTANCE="${INSTANCE:-i-2zeggymuvqez5enic31n}"
REGION="${REGION:-cn-beijing}"
REMOTE_DIR="/opt/wanlianli"
SERVICE="wanlianli-api"
WB="${WORKBENCH:-$HOME/.local/bin/workbench}"
HERE="$(cd "$(dirname "$0")/.." && pwd)"

run() { "$WB" exec --instance-id "$INSTANCE" --region "$REGION" --command "$1" 2>&1 | grep -v "post-quantum\|store now\|may need to be upgraded" ; }

echo "==> 目标实例 $INSTANCE ($REGION)"
if [[ "${1:-}" != "--restart-only" ]]; then
  echo "==> 上传 app.py"
  "$WB" exec --instance-id "$INSTANCE" --region "$REGION" --command "mkdir -p $REMOTE_DIR/data" >/dev/null
  "$WB" upload "$HERE/app.py" "$REMOTE_DIR/app.py" --instance-id "$INSTANCE" --region "$REGION" -f >/dev/null
  echo "==> 上传 systemd unit"
  "$WB" upload "$HERE/deploy/$SERVICE.service" "/etc/systemd/system/$SERVICE.service" --instance-id "$INSTANCE" --region "$REGION" -f >/dev/null
  run "systemctl daemon-reload && systemctl enable $SERVICE >/dev/null 2>&1 || true"
fi

echo "==> 重启服务"
run "systemctl restart $SERVICE && sleep 2 && systemctl is-active $SERVICE"
echo "==> 本机探活"
run "curl -fsS --max-time 5 http://127.0.0.1:8081/api/v1/health && echo"
echo "==> 公网探活"
curl -fsS --max-time 10 https://8-141-101-195.sslip.io/wnl/api/v1/health && echo
echo "✅ 部署完成"
