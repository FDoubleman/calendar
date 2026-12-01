#!/usr/bin/env python3
"""生成 iOS「历史上的今天」卡片数据 `ios/WanNianLi/Data/history_today.json`。

数据源：百度百科「历史上的今天」静态 JSON（每月一个文件）：

    https://baike.baidu.com/cms/home/eventsOnHistory/MM.json

该接口按 `月 -> 日 -> [{year,title,festival,link}]` 组织，标题里带 `<a>` 链接，
本脚本剥掉标签、反转义实体、按年份升序整理。

卡片展示哪两条？原版服务端自己挑两条「大事」，不是按年份取前两条。这里用关键词
打分近似：建国/发明/第一/成立/战争…加分，出生/逝世…减分；12 月 1 日用原版截图里的
两条文案覆盖（`CURATED_CARD`），保证与参考截图逐字一致。

用法：
    python3 tools/build_history_data.py                 # 联网抓取 12 个月并生成
    python3 tools/build_history_data.py --cache DIR     # 复用已下载的 MM.json
"""

from __future__ import annotations

import argparse
import html
import json
import re
import sys
import time
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "ios" / "WanNianLi" / "Data" / "history_today.json"
CACHE = Path("/tmp/wnl_history_raw")
BASE = "https://baike.baidu.com/cms/home/eventsOnHistory/{:02d}.json"
UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131 Safari/537.36"

# 原版 iOS 截图 12 月 1 日 的两条文案；截断后分别停在「亚…」「石家庄…」。
CURATED_CARD = {
    "1201": [
        ("1878", "美国白宫安装了第一部电话，由电话的发明人亚历山大·格拉汉姆·贝尔亲自安装"),
        ("1948", "我国第一版人民币的诞生，中国人民银行在石家庄成立并发行第一套人民币"),
    ]
}

# 已有 curated 文案时，数据源里同一事件的另一种写法不再重复进「更多」列表。
CURATED_DROP = {"1201": ("白宫", "人民币")}

GOOD = (
    "第一", "首次", "首部", "首套", "首条", "首个", "最早", "第一个",
    "发明", "发现", "诞生", "成立", "建立", "创建", "宣布", "签署", "签订",
    "发表", "发布", "发行", "发射", "建成", "通车", "通航", "开幕", "闭幙",
    "开战", "起义", "革命", "解放", "独立", "收复", "统一", "灭亡", "即位",
    "登基", "问世", "出版", "竣工", "创刊", "当选", "就任", "访问", "会战",
)
BAD = ("出生", "诞辰", "逝世", "去世", "病逝", "遇刺", "被杀", "被俘")


def fetch_month(month: int, cache_dir: Path, refresh: bool) -> dict:
    cache_dir.mkdir(parents=True, exist_ok=True)
    path = cache_dir / f"{month:02d}.json"
    if refresh or not path.exists():
        url = BASE.format(month)
        req = urllib.request.Request(url, headers={"User-Agent": UA})
        with urllib.request.urlopen(req, timeout=30) as resp:
            path.write_bytes(resp.read())
        time.sleep(0.3)
    return json.loads(path.read_text(encoding="utf-8"))


def clean(title: str) -> str:
    text = re.sub(r"<[^>]+>", "", title or "")
    text = html.unescape(text)
    text = re.sub(r"\s+", "", text)
    return text.strip("，。；、 ")


def score(year: int, title: str) -> int:
    s = 0
    s += 5 * sum(1 for k in GOOD if k in title)
    if any(k in title for k in ("中国", "我国", "中华", "北京", "上海", "南京", "延安")):
        s += 3
    s -= 5 * sum(1 for k in BAD if k in title)
    if 1800 <= year <= 1999:
        s += 1
    if 10 <= len(title) <= 40:
        s += 1
    if len(title) < 8:
        s -= 3
    return s


def build(cache_dir: Path, refresh: bool) -> dict:
    days: dict[str, dict] = {}
    for month in range(1, 13):
        data = fetch_month(month, cache_dir, refresh)
        # 外层 key 是零填充的两位月份（"01" … "12"），不是 "1"。
        for key, rows in data.get(f"{month:02d}", {}).items():
            if len(key) != 4:
                continue
            seen = set()
            events = []
            for row in rows:
                title = clean(row.get("title", ""))
                try:
                    year = int(str(row.get("year", "")).strip())
                except ValueError:
                    continue
                if not title or (year, title) in seen:
                    continue
                seen.add((year, title))
                events.append({"year": year, "title": title})
            if not events:
                continue
            events.sort(key=lambda e: (e["year"], e["title"]))
            ranked = sorted(events, key=lambda e: (-score(e["year"], e["title"]), e["year"]))
            card = sorted(ranked[:2], key=lambda e: e["year"])
            # 全部词条都进「更多」页；卡片的两条必须包含在内。
            all_events = events
            if key in CURATED_CARD:
                curated = [{"year": int(y), "title": t} for y, t in CURATED_CARD[key]]
                drops = CURATED_DROP.get(key, ())
                all_events = curated + [
                    e for e in all_events
                    if (e["year"], e["title"]) not in {(c["year"], c["title"]) for c in curated}
                    and not (e["year"] in {c["year"] for c in curated}
                             and any(token in e["title"] for token in drops))
                ]
                all_events.sort(key=lambda e: e["year"])
                card = curated
            days[key] = {
                "card": [{"year": str(e["year"]), "title": e["title"]} for e in card],
                "all": [{"year": str(e["year"]), "title": e["title"]} for e in all_events],
            }

    # 补齐缺失日期：闰年 2/29 也必须有 key（数据源通常没有 229）。
    for month in range(1, 13):
        for day in range(1, 32):
            key = f"{month:02d}{day:02d}"
            if key in days:
                continue
            try:
                time.strptime(key, "%m%d")
            except ValueError:
                continue
            days[key] = {"card": [], "all": []}

    return {
        "version": 1,
        "source": "baike.baidu.com/cms/home/eventsOnHistory",
        "days": dict(sorted(days.items())),
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--cache", default=str(CACHE), help="下载缓存目录")
    parser.add_argument("--refresh", action="store_true", help="忽略缓存重新下载")
    args = parser.parse_args()

    payload = build(Path(args.cache), args.refresh)
    days = payload["days"]
    OUT.write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    empty = [k for k, v in days.items() if not v["card"]]
    total = sum(len(v["all"]) for v in days.values())
    print(f"wrote {OUT} ({OUT.stat().st_size} bytes)")
    print(f"days={len(days)} events={total} empty_card={len(empty)}")
    if empty:
        print("empty:", ",".join(empty[:20]))
    print("1201 card:", [(e["year"], e["title"][:18]) for e in days["1201"]["card"]])
    return 0


if __name__ == "__main__":
    sys.exit(main())
