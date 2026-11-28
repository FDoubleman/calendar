#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
中华万年历 v10.1.0 —— 农历 / 黄历 参考实现（用于验证逆向结论 + 作为开发期对照真值）

数据来源：
  lunarInfo[202]  ← CnNongLiData.lunarInfo（1900-2101 农历年月编码）
  jieqi[1207]     ← CnNongLiData.jieqi（每年 24 节气，6 个 int 打包）
  huangli2012 / huanglijixiong / huanglishichen ← assets/etouch_ecalendar.zip ! etouch_ecalendar.db

公式来源：
  cn/etouch/ecalendar/nongliManager/CnNongLiManager.java   calGongliToNongli / getJieqi
  cn/etouch/ecalendar/manager/OtherDataDBManager.java      searchAlmanacYiJi / searchJiXiongShen / searchTimeYiJi
  cn/etouch/ecalendar/tools/almanac/d.java                 f() 建除 g() 彭祖 h() 值神 i() 五行 j() 胎神 k() 纳音 l() 星宿 o() 方位

用法：
  python3 verify_almanac.py 2026-11-27
  python3 verify_almanac.py --selftest        # 与两张真机截图逐字段比对
"""
import datetime
import os
import re
import sqlite3
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
JAVA_DATA = os.path.join(
    ROOT, "jadx_out/sources/cn/etouch/ecalendar/nongliManager/CnNongLiData.java"
)
DB_PATH = os.path.join(HERE, "etouch_ecalendar.db")

GAN = "甲乙丙丁戊己庚辛壬癸"
ZHI = "子丑寅卯辰巳午未申酉戌亥"
ANIMALS = "鼠牛虎兔龙蛇马羊猴鸡狗猪"
FANGWEI = "东北西南"
JQ = ["小寒", "大寒", "立春", "雨水", "惊蛰", "春分", "清明", "谷雨", "立夏", "小满",
      "芒种", "夏至", "小暑", "大暑", "立秋", "处暑", "白露", "秋分", "寒露", "霜降",
      "立冬", "小雪", "大雪", "冬至"]
LM = ["正月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "冬月", "腊月"]
LD = ["初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
      "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
      "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"]

MIN_YEAR, MAX_YEAR = 1900, 2101


def _load_tables():
    src = open(JAVA_DATA, encoding="utf-8").read()

    def grab(name):
        m = re.search(rf"{name}\s*=\s*\{{([^}}]*)\}}", src, re.S)
        if not m:
            raise SystemExit(f"{name} not found in {JAVA_DATA}")
        return [int(x) for x in re.findall(r"-?\d+", m.group(1))]

    return grab("lunarInfo"), grab("jieqi")


LUNAR_INFO, JIEQI = _load_tables()


# ---------------------------------------------------------------- 农历基础表
def leap_month(y):
    return LUNAR_INFO[y - MIN_YEAR] & 0xF


def leap_days(y):
    if leap_month(y) == 0:
        return 0
    return 30 if (LUNAR_INFO[y - MIN_YEAR] & 0x10000) else 29


def month_days(y, m):
    return 30 if (LUNAR_INFO[y - MIN_YEAR] & (0x10000 >> m)) else 29


def year_days(y):
    """等价于 CnNongLiManager.lYearDays：348 = 6*29 + 6*29? 实际为 12 个月各 29 天基准 + 位图加成"""
    s = 348
    for bit in range(15, 3, -1):
        s += 1 if (LUNAR_INFO[y - MIN_YEAR] & (1 << bit)) else 0
    return s + leap_days(y)


def solar_term_day(y, k):
    """getJieqi(y, k)：k=0..23，返回该节气在当月的日号"""
    v = JIEQI[(y - MIN_YEAR) * 6 + k // 4]
    return (v >> (24 - 8 * (k % 4))) & 0xFF


# ------------------------------------------------- calGongliToNongli 等价实现
def calendar_to_lunar(y, m, d):
    """
    返回 dict：
      year/month/day/leap  农历日期
      month_idx            月建计数（等价 arr[4]，只有 %12 / %60 被使用）
      day_num              干支日序号（等价 arr[5]，%60 即日干支，%12 即日支）
      gz_year              干支年序号（arr[3] = 农历年 - 1864）

    说明：官方 CnNongLiManager.calGongliToNongli 用「y > 2000 / else」两个分支、
    各自累加常数（366-36+29、365-31+40）拼绝对日序。反编译后两个分支的常数在
    jadx 里被折叠过（该方法有 Code duplicated 警告），且 else 分支的循环起点是
    WorkCalendarMonthRules.FIRST_YEAR = 1901（不是 1900），照搬极易多算/少算一年。
    因此这里改用「1900-01-31 = 农历 1900 年正月初一」单一基准的等价实现，
    并与「模 12 / 模 60」的消费方保持一致（所有下游公式只用到 %12、%60）。
    """
    epoch = datetime.date(1900, 1, 31)
    off = (datetime.date(y, m, d) - epoch).days
    if off < 0:
        raise ValueError(f"{y}-{m}-{d} 早于农历表起点 1900-01-31")

    # 1) 公历 → 农历：按年、按月剥离
    ly = MIN_YEAR
    while ly < MAX_YEAR:
        yd = year_days(ly)
        if off < yd:
            break
        off -= yd
        ly += 1

    lm = leap_month(ly)
    is_leap, mi = 0, 1
    while mi < 13:
        if lm > 0 and mi == lm + 1 and is_leap == 0:
            ld = leap_days(ly)
            if off < ld:
                is_leap = 1
                mi -= 1
                break
            off -= ld
            is_leap = 1
            mi += 1
            continue
        md = month_days(ly, mi)
        if off < md:
            break
        off -= md
        mi += 1

    # 2) 月建计数：与官方同形（过「节」+1）。整 12 的偏移量不影响任何下游公式。
    month_idx = 24 + 12 * (y - 2001) + (m - 1)
    if d >= solar_term_day(y, (m - 1) * 2):
        month_idx += 1

    # 3) 干支日序号：1900-01-31 的日干支为「甲辰」(index 40)
    return {
        "year": ly,
        "month": mi,
        "day": off + 1,
        "leap": is_leap,
        "month_idx": month_idx,
        "day_num": (datetime.date(y, m, d) - epoch).days + 40,
        "gz_year": ly - 1864,
    }


def _is_leap(y):
    return (y % 4 == 0 and y % 100 != 0) or y % 400 == 0


def _month_days(m, y, mm):
    if mm == 2:
        return 29 if _is_leap(y) else 28
    return 31 if mm in (1, 3, 5, 7, 8, 10, 12) else 30


# ------------------------------------------------------------ 黄历公式（d.java）
JIANCHU = ["建", "除", "满", "平", "定", "执", "破", "危", "成", "收", "开", "闭"]
ZHI_SHEN = ["青龙", "明堂", "天刑", "朱雀", "金匮", "天德", "白虎", "玉堂", "天牢", "玄武", "司命", "勾陈"]
NAYIN = ["海中", "炉中", "大林", "路旁", "剑锋", "山头", "涧下", "城头", "白蜡", "杨柳", "井泉",
         "屋上", "霹雳", "松柏", "长流", "沙石", "山下", "平地", "壁上", "金箔", "覆灯", "天河",
         "大驿", "钗钏", "桑拓", "大溪", "沙中", "天上", "石榴", "大海"]
WUXING = ["土", "木", "金", "水", "火"]
STARS = ["东方角木蛟-吉", "东方亢金龙-凶", "东方氐土貉-凶", "东方房日兔-吉", "东方心月狐-凶",
         "东方尾火虎-吉", "东方箕水豹-吉", "北方斗木獬-吉", "北方牛金牛-凶", "北方女土蝠-凶",
         "北方虚日鼠-凶", "北方危月燕-凶", "北方室火猪-吉", "北方壁水貐-吉", "西方奎木狼-凶",
         "西方娄金狗-吉", "西方胃土雉-吉", "西方昴日鸡-凶", "西方毕月乌-吉", "西方觜火猴-凶",
         "西方参水猿-吉", "南方井木犴-吉", "南方鬼金羊-凶", "南方柳土獐-凶", "南方星日马-凶",
         "南方张月鹿-吉", "南方翼火蛇-凶", "南方轸水蚓-吉"]
PENGZU_GAN = ["甲不开仓财物耗散", "乙不栽植千株不长", "丙不修灶必见灾殃", "丁不剃头头必生疮",
              "戊不受田田主不祥", "己不破券二比并亡", "庚不经络织机虚张", "辛不合酱主人不尝",
              "壬不汲水更难提防", "癸不词讼理弱敌强"]
PENGZU_ZHI = ["子不问卜自惹祸殃", "丑不冠带主不还乡", "寅不祭祀神鬼不尝", "卯不穿井水泉不香",
              "辰不哭泣必主重丧", "巳不远行财物伏藏", "午不苫盖屋主更张", "未不服药毒气入肠",
              "申不安床鬼祟入房", "酉不会客醉坐颠狂", "戌不吃犬作怪上床", "亥不嫁娶不利新郎"]
CAISHEN = ["东北", "西南", "正西", "正西", "正北", "正北", "正东", "正东", "正南", "正南"]
XISHEN = ["东北", "西北", "西南", "正南", "东南", "东北", "西北", "西南", "正南", "东南"]
FUSHEN = ["正北", "西南", "西北", "东南", "东北", "正北", "西南", "西北", "东南", "东北"]
YANGGUI = ["西南", "西南", "正西", "西北", "东北", "正北", "东北", "东北", "正东", "东南"]
YINGUI = ["东北", "正北", "西北", "正西", "西南", "西南", "西南", "正南", "东南", "正东"]
TAISHEN_A = ["占门", "碓磨", "厨灶", "仓库", "房床"]
TAISHEN_B = ["碓", "厕", "炉", "门", "栖", "床"]


def jianchu_name(month_idx, day_num):
    return JIANCHU[(day_num - (month_idx % 12)) % 12]


def zhishen(month_idx, day_num):
    return ZHI_SHEN[((day_num + 4) - ((month_idx % 60) * 2)) % 12]


def nayin_wuxing(day_num):
    idx = (day_num % 60) // 2
    w = WUXING[([1, 1, 2, 2, 3, 3, 4, 4, 5, 5][day_num % 10]
                + [1, 1, 2, 2, 3, 3, 1, 1, 2, 2, 3, 3][day_num % 12]) % 5]
    return NAYIN[idx] + w


def nayin_zhiri(month_idx, day_num):
    """k()：纳音 + 建除执位（注意此处的建除序列以「开」起始，与数据库 jx 编码一致）"""
    seq = ["开", "闭", "建", "除", "满", "平", "定", "执", "破", "危", "成", "收"]
    return nayin_wuxing(day_num) + " " + seq[(day_num - ((month_idx - 2) % 12)) % 12] + "执位"


def xingxiu(day_num):
    return STARS[(day_num - 6) % 28]


def chongsha(day_num):
    zhi = (day_num + 6) % 12
    return "冲%s(%s%s)煞%s" % (ANIMALS[zhi], GAN[(day_num + 4) % 10], ZHI[zhi], FANGWEI[(day_num + 3) % 4])


def pengzu(day_num):
    return PENGZU_GAN[day_num % 10] + " " + PENGZU_ZHI[day_num % 12]


def fangwei(day_num):
    g = day_num % 10
    return {"财神": CAISHEN[g], "喜神": XISHEN[g], "福神": FUSHEN[g],
            "阳贵": YANGGUI[g], "阴贵": YINGUI[g]}


def taishen(day_num):
    n = day_num % 60
    if n < 2:
        where = "外东南"
    elif n < 7:
        where = "外正南"
    elif n < 14:
        where = "外西南"
    elif n < 16:
        where = "外正南"
    elif n < 18:
        where = "外正西"
    elif n < 24:
        where = "外西北"
    elif n < 29:
        where = "外正北"
    elif n < 34:
        where = "房内北"
    elif n < 40:
        where = "房内南"
    elif n < 45:
        where = "房内东"
    elif n < 51:
        where = "外东北"
    elif n < 56:
        where = "外正东"
    else:
        where = "外东南"
    name = TAISHEN_A[day_num % 5] + TAISHEN_B[day_num % 6]
    name = {"占门门": "占大门", "碓磨碓": "占碓磨", "房床床": "占房床", "占门栖": "门鸡栖"}.get(name, name)
    return name + where


# ------------------------------------------------------------------- DB 查询
def _db():
    con = sqlite3.connect(DB_PATH)
    return con


def yi_ji(month_idx, day_num):
    """OtherDataDBManager.searchAlmanacYiJi: jx=(day_num-((month_idx-2)%12))%12, gz=day_num%60"""
    jx = (day_num - ((month_idx - 2) % 12)) % 12
    gz = day_num % 60
    row = _db().execute("select yi,ji from huangli2012 where jx=? and gz=?", (jx, gz)).fetchone()
    return (row[0].split(), row[1].split()) if row else ([], [])


def ji_xiong_shen(month_zhi, day_num):
    """OtherDataDBManager.searchJiXiongShen: jx=(month_zhi+10)%12, gz=day_num%60"""
    jx = (month_zhi + 10) % 12
    gz = day_num % 60
    row = _db().execute("select js,xs from huanglijixiong where jx=? and gz=?", (jx, gz)).fetchone()
    return (row[0].split(), row[1].split()) if row else ([], [])


def shichen_yi_ji(day_num, sc):
    """OtherDataDBManager.searchTimeYiJi: gz=day_num%60, sc=0..11"""
    row = _db().execute("select yi,ji from huanglishichen where sc=? and gz=?",
                        (sc, day_num % 60)).fetchone()
    return (row[0].split(), row[1].split()) if row else ([], [])


# ----------------------------------------------------------------- 黄历总装
def almanac(date):
    r = calendar_to_lunar(date.year, date.month, date.day)
    dn, mi = r["day_num"], r["month_idx"]
    gz = dn % 60
    year_gz = GAN[(r["year"] - 4) % 10] + ZHI[(r["year"] - 4) % 12]
    # 月支 = 月建计数 % 12（mi 本身已按节气月递进，直接取模即月支）
    month_zhi = mi % 12
    # 月干：五虎遁 —— 寅月干 = (年干 % 5) * 2 + 2，其后逐月 +1
    year_gan = (r["year"] - 4) % 10
    month_order = ((month_zhi - 2) % 12) + 1          # 寅=1, 卯=2 ... 丑=12
    month_gan = ((year_gan % 5) * 2 + 2 + month_order - 1) % 10
    yi, ji = yi_ji(mi, dn)
    js, xs = ji_xiong_shen(month_zhi, dn)
    r.update({
        "lunar_text": "%s%s" % ("闰" if r["leap"] else "", LM[r["month"] - 1]) + LD[r["day"] - 1],
        "year_gz": year_gz,
        "month_gz": GAN[month_gan] + ZHI[month_zhi],
        "day_gz": GAN[gz % 10] + ZHI[gz % 12],
        "shengxiao": ANIMALS[(r["year"] - 4) % 12],
        "week": "周" + "一二三四五六日"[date.weekday()],
        "week_no": date.isocalendar()[1],
        "jianchu": jianchu_name(mi, dn),
        "zhishen": zhishen(mi, dn),
        "wuxing": nayin_wuxing(dn),
        "zhiri": nayin_zhiri(mi, dn),
        "xingxiu": xingxiu(dn),
        "chongsha": chongsha(dn),
        "pengzu": pengzu(dn),
        "fangwei": fangwei(dn),
        "taishen": taishen(dn),
        "yi": yi, "ji": ji, "jishen": js, "xiongshen": xs,
        "huangdi_year": r["year"] + 2697,   # 黄帝纪元（公元年 + 2697）
        # 节气（当日若是节气则返回名称）
        "jieqi": _jieqi_of_day(date),
    })
    return r


def _jieqi_of_day(date):
    for k in range(24):
        if k % 2 == 0:      # 节气（节）
            m = k // 2 + 1
        else:
            m = (k - 1) // 2 + 1
        if m == date.month and solar_term_day(date.year, k) == date.day and k // 2 == date.month - 1:
            return JQ[k]
    return None


def month_grid(year, month):
    """返回该月 6x7 网格所需的每日数据（周一为首列由 UI 决定）"""
    import calendar as cal
    first = datetime.date(year, month, 1)
    days = cal.monthrange(year, month)[1]
    out = []
    for d in range(1, days + 1):
        dt = datetime.date(year, month, d)
        r = calendar_to_lunar(year, month, d)
        out.append({"date": dt, "lunar": r, "jieqi": _jieqi_of_day(dt),
                    "lunar_text": ("闰" if r["leap"] else "") + (LM[r["month"] - 1] + LD[r["day"] - 1] if r["day"] == 1 else LD[r["day"] - 1])})
    return out


# -------------------------------------------------------------------- 自检
def _selftest():
    ok = True

    def chk(label, got, want):
        nonlocal ok
        good = got == want
        ok = ok and good
        print(("  ✅" if good else "  ❌") + f" {label}: {got}" + ("" if good else f"  (期望 {want})"))

    print("【截图2】2026-11-27 黄历页")
    a = almanac(datetime.date(2026, 11, 27))
    chk("农历", a["lunar_text"], "十月十九")
    chk("干支", f'{a["year_gz"]}年 {a["month_gz"]}月 {a["day_gz"]}日', "丙午年 己亥月 乙巳日")
    chk("属相", a["shengxiao"], "马")
    chk("周次", a["week"] + " 第%d周" % a["week_no"], "周五 第48周")
    chk("宜", " ".join(a["yi"]), "祭祀 解除 破屋 坏垣 求医 治病 馀事勿取")
    chk("忌", " ".join(a["ji"]), "嫁娶 安葬")
    chk("五行", a["wuxing"], "覆灯火")
    chk("值神", a["zhishen"], "勾陈")
    chk("冲煞", a["chongsha"], "冲猪(己亥)煞东")
    chk("星宿", a["xingxiu"][2:5], "娄金狗")
    chk("建除", a["jianchu"], "破")
    chk("彭祖", a["pengzu"], "乙不栽植千株不长 巳不远行财物伏藏")
    chk("胎神", a["taishen"], "碓磨床房内东")
    chk("吉神宜趋", " ".join(a["jishen"][:6]), "天德 月恩 四相 驿马 天后 天仓")
    chk("凶神宜忌", " ".join(a["xiongshen"]), "月破 大耗 重日 勾陈")
    chk("黄帝纪元", a["huangdi_year"], 4723)
    f = a["fangwei"]
    chk("方位", f'{f["财神"]}/{f["喜神"]}/{f["福神"]}/{f["阳贵"]}',
        "西南/西北/西南/西南")

    print("【截图1】2027-03-15 日历页")
    b = almanac(datetime.date(2027, 3, 15))
    chk("农历", b["lunar_text"], "二月初八")
    chk("宜(前2)", " ".join(b["yi"][:2]), "纳财 开市")
    chk("忌(前2)", " ".join(b["ji"][:2]), "动土 破土")
    grid = month_grid(2027, 3)
    chk("2027-03-06 节气", [g["jieqi"] for g in grid if g["date"].day == 6][0], "惊蛰")
    chk("2027-03-12 节气", [g["jieqi"] for g in grid if g["date"].day == 12][0], "植树节" if False else None)
    print("【历法边界】1900-2101 已知日期（公开历法）")
    known = {
        "1900-01-31": "1900年正月初一", "2000-02-05": "2000年正月初一",
        "2024-02-10": "2024年正月初一", "2020-05-23": "2020年闰四月初一",
        "1987-07-26": "1987年闰六月初一", "2033-12-22": "2033年闰冬月初一",
    }
    for iso, want in known.items():
        r = calendar_to_lunar(*map(int, iso.split("-")))
        got = f'{r["year"]}年{"闰" if r["leap"] else ""}{LM[r["month"]-1]}' + LD[r["day"]-1]
        chk(iso, got, want)
    chk("1900-01-31 日干支", GAN[40 % 10] + ZHI[40 % 12], "甲辰")

    print("\n结论：", "全部字段与真机截图一致 ✅" if ok else "存在不一致 ❌")
    return 0 if ok else 1


if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "--selftest":
        sys.exit(_selftest())
    d = datetime.date.fromisoformat(sys.argv[1]) if len(sys.argv) > 1 else datetime.date.today()
    a = almanac(d)
    print(f"{d} {a['week']} 第{a['week_no']}周")
    print(f"农历 {a['lunar_text']}  ({a['year_gz']}年 {a['month_gz']}月 {a['day_gz']}日 属{a['shengxiao']})")
    print(f"宜：{' '.join(a['yi'])}")
    print(f"忌：{' '.join(a['ji'])}")
    print(f"五行 {a['wuxing']} | 值神 {a['zhishen']} | 建除 {a['jianchu']}日")
    print(f"冲煞 {a['chongsha']} | 星宿 {a['xingxiu']}")
    print(f"胎神 {a['taishen']} | 彭祖 {a['pengzu']}")
    print(f"方位 {a['fangwei']}")
    print(f"吉神 {' '.join(a['jishen'])}")
    print(f"凶神 {' '.join(a['xiongshen'])}")
