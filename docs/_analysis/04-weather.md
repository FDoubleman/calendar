# 04 - 「天气」Tab 实现分析（复刻用）

- 目标 APK：中华万年历 v10.1.0（`cn.etouch.ecalendar`）；唯一事实来源是 jadx 反编译产物 + 线上接口实测。
- 范围：天气 Tab 的页面结构、自定义 View、数据模型、绘制算法、昼夜/背景、城市与定位、缓存与刷新、提醒。
- 只读分析，未修改 `jadx_out/`。

## 证据路径缩写

| 缩写 | 实际路径 |
| --- | --- |
| `src/` | `jadx_out/sources/cn/etouch/ecalendar/` |
| `res/` | `jadx_out/resources/res/` |
| `man/` | `jadx_out/resources/AndroidManifest.xml` |
| `assets/` | `raw/assets/` |
| 顶层包（无 `src/` 前缀） | `d7/`、`e0/`、`o0/`、`r4/`、`h8/` 等 = `jadx_out/sources/<包名>/` |

> 行号为反编译后 Java / 解码后 XML 的行号，可 `grep -n` 复核。类名混淆严重（`a1`/`v0`/`o`/`y`），本文只写能读到的事实，读不出来标 **未确认**。
> 网络层与图标映射部分由 lead 独立实机验证，本文直接引用其结论（`o0/b.java:535-547`、`d7/b.java:95-118`、`src/common/e0.java:346-370`、`src/common/d1.java:37-40`），不重复推导。

---

## 0. 结论速览

1. 天气 Tab = **`WeatherPageFragment`（外壳 + 城市栏）→ `WeViewPager` → 每城市一个 `WeatherFragment`**（`src/module/weather/ui/WeatherPageFragment.java:584-590`、`src/module/main/ui/MainActivity.java:187`）。
2. `WeatherFragment` 里只有一个 `WeRefreshRecyclerView`，**列表只有 1 个 item**；该 item 由 `WeatherViewAdapter` → `o.i()` 返回一整棵代码拼装的 `LinearLayout`（`src/module/weather/component/adapter/WeatherViewAdapter.java:180-183`、`src/tools/weather/o.java:329-331`）。
3. 页面 14 个区块由 `WeatherView` 按 `dataList` 顺序 `addView`，顺序固定：今日卡→24h广告位→生活提示→24小时→15日→banner→40日→视频→高级功能→生活服务→日出广告位→日出日落月相→底部banner→数据来源（`src/tools/weather/WeatherView.java:454-530`、`:669-759`）。
4. 主接口 `https://v2-zhwnlapi.etouch.cn/Ecalender/api/sign/weather`，GET，参数 `app_key=99817749&citykey&date(yyyyMMdd)&pic_ver=4&alarm_ver=2`，**无签名/无 token/无设备号**，实测直接 curl 通（`d7/b.java:95-118`、`o0/b.java:535-547`）。
5. 数据源是**彩云天气**：响应 `source.caiYun=true`、`source.title="彩云天气"`，App 只负责把它显示在页脚（`d7/b.java:203-208`、`src/tools/weather/SourceView.java:53-62`）。
6. 图标 = **两张 21 元素 drawable 索引表 + `switch(type)` 分组**，天气码 1–34，昼夜用 `_n` 后缀图区分（`src/common/d1.java:37-40`、`:325-372`，详见 §4.1）。
7. 三条曲线**全部是三次贝塞尔**：24h 与 15 日用「相邻段长加权 + 0.6 抑制系数」，40 日用「两点中点」控制（`src/tools/weather/Today24HourView.java:150-172`、`src/tools/weather/TemperatureView4Detail.java:188-215`、`src/module/weather/component/widget/Weather40DayTrendView.java:151-161`）。
8. 背景是服务端下发的 **1125×1686 竖版插画**（`observe.day/night.bgPic`）+ 可选 mp4（`dynamicPic`，ExoPlayer+TextureView）；人物是 **Spine「小丽」**（`assets/xiaoli/xiaoli.atlas`，皮肤 `SKIN_NORMAL_01`）（`src/module/weather/component/widget/WeatherBackgroundView.java:29-48`、`h8/a.java:22`、`:58`）。
9. 缓存 = SQLite `EcalendarWeatherCache`（整段 JSON + poi + 时间戳），默认 **6 小时**；前台另有 **5 分钟**「城市变了/太旧就刷」检查（`src/manager/DBManager.java:371-383`、`src/common/l0.java:789-795`、`src/tools/weather/WeatherView.java:435-441`）。
10. 「开启提醒」不做本地闹钟：VIP 才可开，只写两个 SP 开关，真正提醒靠**服务端推送**按开关过滤（`src/module/weather/component/widget/Weather40DayView.java:89-155`、`r4/b.java:790-800`）。

---

## 1. 页面结构与视图层级

### 1.1 入口链

| 环节 | 类 / 资源 | 证据 |
| --- | --- | --- |
| 底部 Tab 第 3 项（天气） | `MainTabLayout` | `src/module/main/ui/MainActivity.java:187`、`:3143-3151` |
| Tab 页面骨架 | `WeatherPageFragment` / `fragment_weather_page.xml` | `src/module/weather/ui/WeatherPageFragment.java:584-590` |
| 单城市页 | `WeatherFragment` / `fragment_weather_view.xml` | `src/module/weather/ui/WeatherFragment.java:576-590` |
| 页面内容 | `WeatherViewAdapter` → `o` → `WeatherView` | `WeatherViewAdapter.java:124-127`、`src/tools/weather/o.java:182-197` |

`WeatherPageAdapter extends CommonStatePagerAdapter`，每个城市一个 `WeatherFragment.newInstance(pos, cityKey, isLocate, playCombinationAnim)`（`src/module/weather/component/adapter/WeatherPageAdapter.java:9-11`、`src/module/weather/ui/WeatherPageFragment.java:773`）。

### 1.2 `fragment_weather_page.xml`（Tab 外壳，152 行）

```
FrameLayout(weather_parent_layout)                                  :2-6
├── ImageView weather_base_bg_img        // default_weather_bg，全宽，高 z.b()，:7-14
├── LinearLayout weather_empty_layout    // 空态「选择城市」，:17-42
├── WeViewPager weather_view_pager       // ★ 城市页容器，:43-48
├── RelativeLayout weather_top_layout    // ★ 顶部城市栏
│   ├── TextView weather_city_txt        // drawableStart=weather_icon_tianjia(＋)，:52-68
│   ├── MagicIndicator weather_city_indicator   // 多城市圆点，:69-76
│   └── LinearLayout llWeatherActions    // 右侧动作区，:80-146
│       ├── ETADLayout weather_ad_layout // 语音(audio_playing_view/weather_sound_img) + 顶栏广告，:85-114
│       └── LinearLayout llWeatherShare  // 分享(ic_home_weather_share + 文字)，:117-146
└── FortunePickPopView pick_pop_view     // 求签浮层（非天气功能），:148-152
```

- 城市标题 = `weather_city_title`（`%1s  %2s`）= **本地城市名 + poi**，即「海淀区  创富大厦」；poi 空则只显示城市名（`src/module/weather/ui/WeatherPageFragment.java:1113-1117`、`res/values/strings.xml:3853`）。
- 城市名点击 → `AddCityActivity`（`WeatherPageFragment.java:980-982`）。
- **页面顶部没有独立「定位」按钮**：`drawableStart` 是「＋添加城市」；定位入口在城市管理页 `ChooseCityActivity.ll_gps`（`src/tools/weather/ChooseCityActivity.java:575-590`、`:624-651`）。若截图确有定位图标，**未确认**版本来源。

### 1.3 `fragment_weather_view.xml`（单城市页，185 行）完整视图树

```
ConstraintLayout(ll_root)                                          :2-6
├── WeatherBackgroundView weather_bg_view   高 common_len_800px     :7-11
├── RelativeLayout title_rl → View weather_top_view  状态栏占位      :12-21
├── SpineAnimView spine_anim_view  380×636px，end 对齐，mb 114dp    :22-29
├── FrameLayout fl_speak_weather（gone）气泡 + 麦克风 + Lottie       :30-55
├── ImageView iv_bubble_ads  118×118px                              :56-63
├── View spine_location_view                                        :64-69
├── WeRefreshRecyclerView weather_refresh_layout  mb common_len_105px :70-77
├── TextView spine_msg_txt（gone）人物对话气泡                       :78-89
├── View spine_ad_close_view（gone）                                :90-99
└── CardView spineAiQuestionView（gone）AI 问天气卡（渐变边框+文案+箭头） :100-184
```

**整页内容不在这里**：本布局只放背景、人物、刷新容器、浮层；业务内容在 RecyclerView 的唯一 item 中，代码里用 1 个空 `e0.v0` 占位（`src/module/weather/ui/WeatherFragment.java:576-590`）。

页面几何常量（复刻必看）：

| 量 | 值 | 证据 |
| --- | --- | --- |
| 背景高度 | `z.b(ctx) = max(z.c(ctx) - 76dp, 710px + 76dp)`；`z.c(ctx) = min(屏高 - 202dp, 屏宽×562/375)` | `src/tools/weather/z.java:19-33`、`src/module/weather/ui/WeatherFragment.java:561-567` |
| 顶部状态栏占位 | `46dp + 刘海高度` | `src/module/weather/ui/WeatherFragment.java:553-559` |
| 背景滚动淡出阈值 | `mMaxScrollAlphaY = 背景高 - 78dp` | `WeatherFragment.java:565` |
| 今日卡高度 | `z.f(ctx) = max(z.c(ctx) - 76dp, 710px)` | `src/tools/weather/y.java:255-262`、`src/tools/weather/z.java:92-96` |
| 人物尺寸 | `380dp × 656dp`（按 `i8.a.a()` 屏幕缩放系数） | `src/tools/weather/y.java:848-849` |

### 1.4 内容根装配（`main_view_weather.xml`，15 行）

```
FrameLayout(rl_root)
├── RelativeLayout rl_weather_share   // 分享截图专用层（invisible）
└── FrameLayout fl_content            // ★ WeatherView 挂载点
```

`o` 流程：inflate → `x()` 取两个容器 → `A()` → `e()` 内 `new WeatherView` 并 `fl_content.addView(...)`（`src/tools/weather/o.java:182-197`、`:225-300`）。

`WeatherView.onCreate`：`Init()`（建全部子 View）→ `setDataToView()`（定顺序）→ `for: addView(getView(i))`（`src/tools/weather/WeatherView.java:544-553`）。

### 1.5 区块安装顺序与数据来源

| # | `f23113a` | View | 布局文件 | 数据（`e0.a1`） | 证据 |
| --- | --- | --- | --- | --- | --- |
| 1 | 0 | `y` 今日卡 | `weather_today_view.xml` | `observe` + `D[today]` + `S` | `WeatherView.java:676-679`、`:457-460` |
| 2 | 10 | `WeatherIndexAdView` 24h 广告位 | `layout_weather_index_ad.xml` | 广告 SDK | `:680-685`、`:486-488` |
| 3 | 21 | `WeatherLifeTipView` 生活提示 | `view_weather_life_tip.xml` | **`F`（basic_life_indexes，2 项）** | `:688-691`、`:624` |
| 4 | 2 | `WeatherHourView` 24 小时 | `view_weather_hour.xml` | `H`(hourfc) | `:692-695`、`:461-463` |
| 5 | 1 | `WeatherTrendView` 15 日 | `weather_temperature.xml` + `weather_trend_view_item_up.xml` | `D`(forecast15) | `:696-699`、`:464-466` |
| 6 | 8 / 11 | `WeatherBannerView` / 15日广告位 | `layout_weather_banner.xml` | 广告 | `:700-710` |
| 7 | 14 | `Weather40DayView` 40 日摘要 | `view_weather_40_day_trend.xml` | `P`(forecast40_v2) | `:711-714`、`:516-518` |
| 8 | 15 | `WeatherVideoForecastView` | `view_weather_video_forecast.xml` | `V`(video_fc) | `:715-718` |
| 9 | 16 | `WeatherSeniorFuncView` 高级功能 | `view_weather_typhoon.xml` | 无（纯入口） | `:719-722` |
| 10 | 4 | `WeatherIndexView` 生活服务宫格 | `view_weather_zhishu_new.xml` + `view_weather_zhishu_item.xml` | `E` + `I`(xianhao) | `:723-726`、`:471-473` |
| 11 | 12 | 日出日落广告位 | `layout_weather_index_ad.xml` | 广告 | `:727-732` |
| 12 | 5 | `WeatherSunMoonView` | `view_weather_sun_moon.xml` | `D[today].sunrise/sunset` + `L/Q` | `:733-736` |
| 13 | 17 | `WeatherBottomBanner` | `weather_bottom_ad.xml` | 广告 | `:737-742` |
| 14 | 7 | `SourceView` | `weather_source_view.xml` | `source.title` | `:743-746` |

广告位是否插入由服务端开关决定：`o4.a.g("weather_24_hour" / "weather_15_day" / "weather_sunrise_sunset" / "weather_banner" / "weather_bottom_banner")`，返回 null 则整块不存在（`WeatherView.java:680-742`）。复刻可直接省略第 2/6/11/13 块。

### 1.6 自定义 View 职责与数据字段

| View | 职责 | 关键字段/方法 | 证据 |
| --- | --- | --- | --- |
| `WeatherBackgroundView`(FrameLayout) | 背景图 + 背景视频双层；静态图淡入，mp4 走 ExoPlayer→TextureView | `setWeatherBackground(bg,dyn,isShow)`、`startStaticFadeAnimation()` | `WeatherBackgroundView.java:29-48`、`:522`、`:550` |
| `y` 今日卡 | 大字温度/天气/AQI/风/湿度、今明两日卡、预警滚动、雨卡、人物广告 | `tv_nowtemp`/`tv_nowweather`/`tv_aqi_tag`/`tv_feng`/`tv_shidu`/`today_weather_*`/`tom_weather_*` | `src/tools/weather/y.java:788-840`、`:460-565` |
| `WeatherHourView` | 24h 卡外壳（标题 + 「今日详情」+ 左侧高/低温、AQI、风力标签） | 内嵌 `Today24HourView` | `src/tools/weather/WeatherHourView.java:72-126`、`res/layout/view_weather_hour.xml` |
| `Today24HourView`(自绘) | 24h 曲线 + 面积渐变 + 天气图标 + AQI 色条 + 风力条 + 时间轴 | `setHourItems(list,a1,max,min)` | `Today24HourView.java:343-360`、`:607-660` |
| `WeatherTrendView` | 15 日卡：横向滚动曲线 + 每日一列 | `m(a1)`→`f23099w = a1.D` | `WeatherTrendView.java:160-180`、`:396-403` |
| `TemperatureView4Detail`(自绘) | 15 日双曲线（高温蓝/低温红）+ 点位圆点 + 7 条网格 | `setTemperature(list, todayIndex, w, h)` | `TemperatureView4Detail.java:120-186`、`:308-316` |
| `Weather40DayView` | 40 日摘要：升温/降温天数、雨雪天数、VIP 提醒条 | `set40DayTrendData(a1)` | `Weather40DayView.java:186-220` |
| `Weather40DayTrendView`(自绘) | 40 日详情大图：曲线 + 轴 + 选中浮层 | `setWeatherData(List<v0>)` | `Weather40DayTrendView.java:65-161` |
| `WeatherIndexView` | 生活服务宫格（4 列，最多 16 项），首项替换为限行 | `i(a1)`、`GridLayoutManager(ctx,4)`、`subList(0,16)` | `WeatherIndexView.java:195`、`:200-252` |
| `WeatherIndexAdapter` | 宫格 item（图标 + 数值 + 短名 + 提示） | `view_weather_zhishu_item.xml`（`iv_logo`/`tv_control_num`/`tv_text`/`tv_life_tip`） | `WeatherIndexAdapter.java:20` |
| `WeatherLifeTipView` | 今日卡内两条生活提示（穿衣 / 雨具） | `setData(List<e1>)`（来自 `a1.F`）、点击弹 `WeatherLifeDialog` | `WeatherView.java:624`、`src/tools/weather/views/WeatherLifeTipView.java:322-327` |
| `WeatherSunMoonView` | 日出日落 + 白昼时长 + 月升月落 + 月相 | `initData(a1)`、`showSunInfo(v0)`、`showMoonInfo(WeatherMoonBean)` | `WeatherSunMoonView.java:87-170` |
| `WeatherSeniorFuncView` | 「高级功能」：台风灾害预警、天气周报（VIP） | `onTyphoonClick()`、`onWeeklyWeatherClick()` | `WeatherSeniorFuncView.java:36-63`、`:79` |
| `SourceView` | 页脚「天气信息来自 X」 | `c(a1)` 读 `a1.f100874t` | `SourceView.java:53-62` |
| `WeatherRainCardView` | 分钟级降雨卡（可展开/收起，高度动画） | 读 `a1.J`(WeatherMinuteBean) | `y.java:801-817`、`WeatherRainCardView.java` |

### 1.7 三个「名字像天气页、实际不在天气页」的组件

| 组件 | 真实职责 | 是否被天气页使用 | 证据 |
| --- | --- | --- | --- |
| `WeatherMainCardView` | **日历 Tab 顶部翻牌卡**：天气/运势两张卡用 `ViewFlipper` 轮播，含「选择城市」、`mTvWeatherTip` 显示「仅可查询40天内天气」、空态图 | 否（全仓无天气页引用） | `src/module/weather/component/widget/WeatherMainCardView.java:44-60`、`:240-270` |
| `WeatherCalendarView` | **日历 Tab 顶部小天气条**（`layout_calendar_top_weather`）：城市 + 温度 + 天气文本三行，数据取 `ApplicationManager.X().i0()` | 否 | `WeatherCalendarView.java:34-46` |
| `WeatherMoonLayout` | 月相卡独立组件：今日月相（名称/升落时间/网络图）+ 未来 5 天月相横排 + 详情弹窗，数据 `List<WeatherMoonBean>`，`MOON_LIST_SIZE=5` | 否（只有自己的 ViewBinding 引用） | `WeatherMoonLayout.java:27-140`、`res/layout/layout_weather_moon.xml`、`item_weather_moon_feature.xml` |

> 天气页的月相由 `WeatherSunMoonView` 负责（见 §1.6 / §4.8），`WeatherMoonLayout` 是遗留/未接线组件。复刻时可参考它的「未来 5 天月相」交互。

### 1.8 Adapter / Item 布局清单

| 用途 | Adapter | Item 布局 | 证据 |
| --- | --- | --- | --- |
| 天气主列表（1 项） | `WeatherViewAdapter extends CommonRecyclerAdapter<v0>` | 无 XML | `WeatherViewAdapter.java:20`、`:180-183` |
| 城市页 ViewPager | `WeatherPageAdapter extends CommonStatePagerAdapter` | `fragment_weather_view.xml` | `WeatherPageAdapter.java:9-11` |
| 15 日每一列 | 无（动态 addView） | `weather_trend_view_item_up.xml` | `WeatherTrendView.java:396-403` |
| 生活服务宫格 | `WeatherIndexAdapter extends BaseQuickAdapter<e1>` | `view_weather_zhishu_item.xml` | `WeatherIndexAdapter.java:20` |
| 预警滚动条 | `WeatherAlarmAdapter` | `item_weather_alarm.xml` | `y.java:789-793` |
| 15 日详情日期条 / 横卡 | `WeatherDateAdapter` / `WeatherForecastAdapter` | `item_weather_15day_date.xml` / `item_weather_calendar.xml` | `WeatherForecastAdapter.java:24` |

---

## 2. 网络层（引用 lead 的实机结论，仅补页面侧需要的部分）

### 2.1 主接口

| 项 | 值 | 证据 |
| --- | --- | --- |
| 基址 | `https://v2-zhwnlapi.etouch.cn`（`f105566b`） | `o0/b.java:535-547` |
| 路径 | `/Ecalender/api/sign/weather` | 同上 |
| 方法 | GET（只带 `User-Agent` 头） | `src/manager/NetManager.java:820-833`、`:1226-1245` |
| 参数 | `app_key=99817749`、`citykey`、`date=yyyyMMdd`、`pic_ver=4`、`alarm_ver=2` | `d7/b.java:95-118` |
| 鉴权 | **无**（无 `app_sign`、无 token、无 devid；实测去掉 `app_key` 仍返回 200） | 实测；`NetParams.java:10-20` 只拼调用方参数 |
| 第二请求 | `{host}/Ecalender/api/sign/weather/minute_precipication?city_key=` | `d7/b.java:109` |
| 响应 | gzip，需 `--compressed`；`meta.status==1000` 视为成功 | `d7/b.java:172-177` |
| 解析 | `e(String,String)` 在 `d7/b.java:140-577`；同构重复实现 `f()` 在 `:580-1015`（实际调用方用 `f()`） | `d7/b.java:140`、`:580` |

### 2.2 其它接口

| 用途 | URL | 参数 | 证据 |
| --- | --- | --- | --- |
| 城市搜索/热门/GPS 反查 | `{host}/Ecalender/api/sign/city`（`o0.b.C`） | `app_key`、`type=gps\|search\|hotV2`、`keyword`、`lat`、`lon`、`foreign`、`adcode`；`type=gps` 时再加 `t=now`、`gpstype=gd` | `src/common/e0.java:346-370`、`o0/b.java:548` |
| 台风 | `/Ecalender/api/sign/weather/typhoon?city_key=` | + 公共参数 | `src/o4/a.java:588-596` |
| 天气周报 | `/Ecalender/api/sign/weather/weekly_board?city_key=` | + 公共参数 | `src/o4/a.java:598-604` |
| 历史天气 | `/Ecalender/api/weather/history` | `city_key, year, month` | `src/o4/a.java:582-588` |
| 插屏天气卡 | `/Ecalender//api/sign/weather/card`（双斜杠） | 公共参数 | `src/common/http/ApiConfigure.java:36` |
| 天气纠错 | `{f105561a}/feedback/weather_feedback` (POST) | JSON body | `src/o4/a.java:562-568` |

`sign/city` 实测（2026-11-27）：

```bash
curl --compressed "https://v2-zhwnlapi.etouch.cn/Ecalender/api/sign/city?app_key=99817749&type=search&keyword=海淀"
# {"data":[{"name":"海淀区","cityid":"101010200","prov":"北京","prov_en":"beijing",
#           "upper":"北京市","city_level_id":"101010100","city_level_name":"北京市",
#           "country":"中国","type":0}],"status":1000}
curl --compressed ".../sign/city?app_key=99817749&type=hotV2"
# data.hot_national[28] + data.hot_international[12]
```

解析在 `e0.w(String)`：`data[].name / prov / cityid / city_level_id / upper`（`src/common/e0.java:444-468`）。

### 2.3 公共参数与签名（仅新式 `u0.a` 接口用）

`NetManager.addParameter4Request` 补 `app_key, app_ts, uid, auth_token, up=ANDROID, m/acctk/devid/device_id, ver_code/ver_name/channel, city_key, os_version, local_svc_version, oaid/aaid/df_id/cid/vendor, activate_time/last_access_time/ad_strategy_time/today_start_num`，最后算 `app_sign`（`src/manager/NetManager.java:595-690`）。

- 老式：`app_sign = MD5(按 key 升序 "k"+"v" 拼接 + APP_SECRET)`（`src/manager/UtilsManager.java:3860-3881`）。
- 新式：`app_sign = MD5(METHOD + "#" + path + "#" + "k=v&..." + "#" + body + "#" + APP_SECRET)`（`src/common/http/AppRequestInterceptor.java:47-84`）。
- `APP_SECRET` 来自 native：`EcalendarLib.getAppSecret(String)`（`cn/weli/common/libs/EcalendarLib.java:45`、`:67-69`、`src/module/main/a.java:158-160`）。`.so` 内有 `CALENDAR_ZH_APP_SECRET` / `CALENDAR_LIFE_APP_SECRET` 常量与多个 32 位 hex 串，**具体映射未确认**。
- 天气主接口**不走这条路径**，复刻无需实现签名。

---

## 3. 数据模型

字段名大量用拼音（`wthr/wd/wp/shidu/tigan`），下面的「中英对照」是复刻时最容易踩坑的地方。

### 3.1 字段中英对照

| JSON 键 | 中文含义 | 英文语义 | 单位/格式 | 证据 |
| --- | --- | --- | --- | --- |
| `wthr` | 天气现象 | weather | 文本「晴」；**`hourfc[].wthr` 例外=温度整数** | `d7/b.java:186`、`:511-516` |
| `type` | 天气码 | weather code | 1–34 | `d7/b.java:187`、`d1.java:325-372` |
| `type_desc` | 天气描述 | type description | 「晴」 | `e0/x0.java:40` |
| `third_type` | 第三方天气码 | third-party code | 彩云枚举，带 `_DAY/_NIGHT` 后缀；**客户端不解析**（全仓无 `CLEAR_NIGHT` 引用） | 实测；`x0.java` 无该字段 |
| `wd` | 风向 | wind direction | 「西北风」 | `d7/b.java:185` |
| `wp` | 风力 | wind power / force | 「2级」 | `d7/b.java:182` |
| `wp_max` | 最大风力 | max wind | int，实测 17，语义**未确认** | `d7/b.java:265` |
| `shidu` | 湿度 | humidity（拼音） | 已带 `%` | `d7/b.java:183` |
| `tigan` | 体感温度 | feels-like | ℃ | `d7/b.java:184` |
| `temp` | 温度 | temperature | ℃ | `d7/b.java:181` |
| `high` / `low` | 最高/最低温 | high / low | ℃（实测为 int，代码按 string 取） | `d7/b.java:249-250` |
| `sunrise` / `sunset` | 日出/日落 | sunrise / sunset | `HH:mm` | `d7/b.java:251-252` |
| `aqi` | 空气质量指数 | AQI | 数值；`hourfc[].aqi` 是 int | `d7/b.java:253`、`e0/x0.java:13` |
| `aqi_level` / `aqi_level_name` | AQI 等级 / 等级名 | AQI level / name | 1–6 / 优…严重 | `e0/x0.java:10-16` |
| `pm25/pm10/o3/so2/no2/co` | 六项污染物 | pollutants | µg/m³（CO 为 mg/m³） | `e0/w0.java:14-24` |
| `quality` | 空气质量等级 | quality | 「优」 | `e0/w0.java:26` |
| `precipitation` / `prep` | 降水量 / 降水标记 | precipitation | 字符串 / 1=雨 2=雪 3=高温 | `e0/v0.java:92`（prep）、`d7/b.java:263`（precipitation）、`WeatherForecastAdapter.java:48-54` |
| `humidity` | 湿度（15 日） | humidity | 「25%」 | `d7/b.java:263` |
| `comfort_level` | 舒适度 | comfort | 「日趋冷」 | `d7/b.java:264` |
| `uv_index/_max/_level` | 紫外线 | UV | 数值 / 文本 | `d7/b.java:266-268` |
| `notice` | 天气提示 | notice | 一句话 | `d7/b.java:259`、`:273` |
| `bgPic/smPic/dynamicPic` | 背景大图/小图/动效 | background/small/dynamic picture | URL（png/png/mp4） | `d7/b.java:190-201` |
| `rise_time/fall_time` | 月升/月落 | moonrise/moonset | `HH:mm` + `_flag`(-1/0/1) | `WeatherMoonBean.java:13-20` |
| `moon_icon` | 月相图标序号 | moon icon | 「19」→ `home_icon_moon19` | `WeatherMoonBean.java:18`、`d1.java:46` |
| `f_number` / `f_date` | 限行尾号 / 限行日期 | traffic restriction | 「4,9」/ `yyyyMMdd` | `e0/z0.java:14`、`:26` |
| `wcity` | 城市白名单 key | — | `["w_101010100"]` | `d7/b.java:176` |

### 3.2 顶层 `e0.a1`（一次请求的全部天气）

`e0/a1.java:39-131`；解析 `d7/b.java:160-577`。

| 字段 | 来源 | 含义 |
| --- | --- | --- |
| `f100855a` | 本地 | 城市 key |
| `f100856b` | `meta.status` | 0 成功 / 1 失败 |
| `f100857c` | `meta.city` | 城市名（「北京市」，**不等于**页面标题的城市名） |
| `f100859e` | `observe.temp` | 当前温度 |
| `f100860f` / `f100862h` / `f100861g` / `f100863i` / `f100872r` / `f100871q` | `observe.wp/wd/shidu/tigan/wthr/type` | 风/湿/体感/天气/码 |
| `f100865k..m` / `f100868n..p` | `observe.day/night.*` | 背景三件套（昼/夜） |
| `f100864j` | `meta.upper` | 上级城市名 |
| `f100873s` | 本地 | 解析时间戳 ms |
| `f100874t` / `f100875u` / `f100877w` | `source.title/link/icon` | 数据来源 |
| `f100876v` / `f100878x` / `f100879y` | `meta.html_url` / `source.third_city_key` / `meta.post_id` | 分享/彩云 key |
| `D` | `forecast15[]` | 15 日（**16 条，含昨天**） |
| `K` | `forecast40[]` | 40 日（缺失时 `K = D`） |
| `E` | `all_life_indexes[]` | 生活服务 16 项 |
| `F` | `basic_life_indexes[]` | **穿衣 + 雨具（2 项）→ 今日卡生活提示** |
| `G` | `life_indexes[]` | 6 项（骑行/路况/运动/约会/雨具/心情） |
| `H` | `hourfc[]` | 24 小时 |
| `I` | `xianhao[]` | 限行（4 条） |
| `J` | `rain_detail.data` | 分钟降雨 |
| `L` / `M` | `moon_phases[]` | 月相列表 / 按 `date` 索引 |
| `N` / `R` | `alarms[]` / `alarm` | 预警 |
| `O` / `P` / `V` | `anomaly` / `forecast40_v2` / `video_fc` | gson 子对象 |
| `Q` | — | 当日月相（空则回退 `L.isToday()`） |
| `S` | `evn` | 空气质量 |
| `U` | `weatherUrls` | 更多页 URL |
| `W` / `X` | `weather_life_indexes` / `tip_error` | 生活提示原文 / 错误串 |

`a1` 还带几个取数助手：`g()` 今天在 `D` 中的下标、`f()` 取今天/明天/后天三条、`i()` 限行今日下标、`d(y,m,d)` 月相今日下标（`e0/a1.java:330-365`、`:290-320`）。

### 3.3 `e0.v0`（一天，15 日与 40 日共用）

`e0/v0.java:20-118`，解析 `d7/b.java:238-277`（15 日）/ `:285-346`（40 日）。

`date, high, low, sunrise, sunset, aqi, prep, day{wthr,wd,wp,type,bgPic,smPic,notice}, night{同}, humidity, comfort_level, precipitation, wp_max, uv_index, uv_index_max, uv_level, forecastUrl, forecastAirUrl`。

> 差异：40 日只解析 `date/high/low/sunrise/sunset/aqi/prep/day/night`，**没有 humidity/comfort/uv**。

### 3.4 `e0.x0`（24 小时单点）

`e0/x0.java:6-31`，解析 `d7/b.java:511-533`。

| 字段 | JSON | 说明 |
| --- | --- | --- |
| `f101399d` | `time` | **14 位 `yyyyMMddHHmm`** |
| `f101400e` | `wthr` | ⚠ **温度整数**（曲线直接用） |
| `f101405j` | `type_desc` | 天气文本 |
| `f101404i` | `type` | 天气码，缺省 14 |
| `f101401f` / `f101402g` / `f101403h` | `shidu`/`wp`/`wd` | 湿度/风力/风向 |
| `f101397b` / `f101396a` / `f101398c` | `aqi`/`aqi_level`/`aqi_level_name` | AQI 三件套 |
| `f101406k` | `cma` | 气象局子对象（实测无此字段 → 空对象） |
| `f101407l` | `hourfcUrl` | 详情 URL |

### 3.5 `e0.w0`（`evn`）与 `e0.e1`（生活指数）

- `w0`：`aqi, quality, pm25, pm10, o3, so2, no2, co, mp, suggest, time` + 七个 `*_level`（`e0/w0.java:8-60`）。
- `e1`：`name, short_name, value, valueV2, desc, link, ext.icon, ext.statsKey`（`e0/e1.java:12-28`、`d7/b.java:354-376`）。
  - 宫格显示 `short_name` + `valueV2`；点击：`link` 空则弹 `WeatherLifeDialog`，否则开 WebView（`WeatherIndexView.java:121-199`）。
  - **图标是网络 URL**（`ext.icon`，`https://file.bjzhaxikj.net/weather/index/*.png`），本地兜底 `zs_ic_*` 由名称前缀匹配（`src/tools/weather/z.java:54-93`）。

### 3.6 其它

| 模型 | 字段 | 证据 |
| --- | --- | --- |
| `e0.z0` 限行 | `title, f_date, share_link, action_type(webview/post), item_id, f_number("4,9"), post_id, click_url, icon, new_title` | `e0/z0.java:8-50` |
| `WeatherMoonBean` | `date, rise_time, fall_time, rise_time_flag/fall_time_flag, name, type, moon_icon, img, notice` | `src/bean/net/weather/WeatherMoonBean.java:11-22` |
| `WeatherForecastBean` | `up_days, down_days, rain_days, snow_days, high_days, low_days, rain_icon, temp_icon`（实测另有 `haze_days/water_days/average_temp`，未用） | `src/bean/net/weather/WeatherForecastBean.java:4-13` |
| `WeatherMinuteBean` | `is_rain, rain_intensity, desc, short_desc, tip{title,content}, datas[{time,precipitation}]` | `WeatherMinuteBean.java:8-45` |
| `e0.m` 城市 | `f101101d`=name、`f101103f`=cityid、`f101111n`=poi、`f101113p`=prov、`f101114q`=upper、`f101110m`=DB 主键 | `e0/m.java:8-41` |

---

## 4. 渲染规则

### 4.1 天气码 `type` ∈ [1,34] → 图标（完整表）

两张表都是 21 元素，索引一一对应（`src/common/d1.java:37-40`）：

```java
f5719e = { chancerain, chancerain_n, chancesnow, chancesnow_n, chancestorm, chancestorm_n,
           mostlycloudy, dust, fog, fog_n, icyrain, lightrain, mostlycloudy, mostlycloudy_n,
           no, rain, snow, storm, sunny, sunny_n, cloudy }   // 前缀 new_weather_
f5720f = 同上顺序，前缀 icon_weather_calendar_
```

分组函数 `d1.m(type, isNight)`（`src/common/d1.java:325-372`）：

| `type` | 归类 | 代表现象（服务端 `wthr`） | 昼夜区分 | 索引 | drawable（`new_weather_*`） | 实测 `third_type` |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 晴 | 晴 | 是 | 18 / 19 | sunny / sunny_n | `CLEAR`, `CLEAR_DAY`, `CLEAR_NIGHT` |
| 2 | 多云 | 多云 | 是 | 12 / 13 | mostlycloudy / mostlycloudy_n | `PARTLY_CLOUDY(_DAY/_NIGHT)` |
| 3 | 阵雨 | 阵雨 | 是 | 0 / 1 | chancerain / chancerain_n | — |
| 4 | 雷阵雨 | 雷阵雨 | 是 | 4 / 5 | chancestorm / chancestorm_n | — |
| 5 | 雷阵雨伴冰雹 | 雷阵雨伴有冰雹 | 否 | 17 | storm | — |
| 6 | 雨夹雪 | 雨夹雪 | 否 | 10 | icyrain | — |
| 7 | 冻雨 | 冻雨 | 否 | 10 | icyrain | — |
| 8 | 小雨 | 小雨 | 否 | 11 | lightrain | — |
| 9 | 小到中雨 | 小到中雨 | 否 | 11 | lightrain | — |
| 10–18 | 中/大雨及以上 | 中雨、大雨、暴雨、大暴雨、特大暴雨、中到大雨、大到暴雨… | 否 | 15 | rain | — |
| 19 | 阵雪 | 阵雪 | 是 | 2 / 3 | chancesnow / chancesnow_n | — |
| 20–26 | 雪 | 小雪、中雪、大雪、暴雪、小到中雪… | 否 | 16 | snow | 20 → `LIGHT_SNOW` |
| 27 | 雾 | 雾 | 是 | 8 / 9 | fog / fog_n | — |
| 28–31 | 沙尘 | 浮尘、扬沙、沙尘暴、强沙尘暴 | 否 | 7 | dust | — |
| 32 | 未知 | — | 否 | 14 | no | — |
| 33 | 霾 | 霾 | 是 | 8 / 9 | fog / fog_n | `LIGHT_HAZE` |
| 34 | 阴 | 阴 | 否 | 20 | cloudy | `CLOUDY` |

说明（事实边界）：

- 代码**不区分** 10–18、20–26 之间的细分，全部映射到同一个 drawable；因此「中雨/大雨/暴雨」在天气页外观相同。
- 中文现象文本来自服务端 `wthr`，不是由 `type` 反查；`d1.n(String, isNight)` 只是**文本→索引**的回退表（`src/common/d1.java:374-425`），比如「霾」→8/9、「中到大雨」→15。
- `third_type` 为彩云原始枚举（带 `_DAY/_NIGHT`），**客户端没有解析**（全仓搜不到 `CLEAR_NIGHT`）。
- 6 套皮肤数组供不同页面用：`f5716b`(weather_*)、`f5717c`(future_weather_*)、`f5718d`(main_weather_*)、`f5719e`(new_weather_* ← 天气页)、`f5720f`(icon_weather_calendar_*)、`f5721g`(白色版)（`src/common/d1.java:21-28`）。
- 文件名工具 `d1.a(type, isDay)` 返回 `"weather_sunny.png"` 形式（`d1.java:47-97`），用于分享/缓存；与 `m()` 基本一致但有细微差异（6/7、8/9 合并规则相同）。

### 4.2 AQI 分级配色与文案

| AQI | 等级名 | 文字色 | 徽标背景 |
| --- | --- | --- | --- |
| ≤50 | 优 | `#5fc67b` | `aqi_bg_new_1` |
| 51–100 | 良 | `#f0d238` | `aqi_bg_new_2` |
| 101–150 | 轻度 | `#ec8e5d` | `aqi_bg_new_3` |
| 151–200 | 中度 | `#ee8585` | `aqi_bg_new_4` |
| 201–300 | 重度 | `#ee5858` | `aqi_bg_new_5` |
| >300 | 严重 | `#a352dc` | `aqi_bg_new_6` |

证据：`src/common/d1.java:99-115`（文字色）、`:158-190`（背景）、`:270-300`（等级名读 `R.array.weather_enviroment_level`）、`res/values/colors.xml:1103-1113`、`res/values/arrays.xml:752-758`。

- 徽标文本 = `等级名 + " " + 数值`（空格来自 `PPSLabelView.Code`）（`src/tools/weather/y.java:548`）。
- 24h AQI 条：颜色同表，当前列不透明、其余 40% alpha（`getAlphaColor(color,102)`）（`Today24HourView.java:216-224`）。
- 污染物单条进度（环境详情页）用各自 `*_level` 着色（`w0.f101385l`…）。

### 4.3 24 小时折线（`Today24HourView`）

几何常量（dip，`src/tools/weather/Today24HourView.java:343-360`）：

| 量 | 值 |
| --- | --- |
| 列宽 `ITEM_WIDTH` | 26dp |
| 控件高 `mHeight` | 195dp |
| 底部时间区 `bottomTextHeight` | 29dp |
| 曲线顶 `tempBaseTop` | 50dp |
| 曲线底 `tempBaseBottom` | 195-29-50-12-17-8 = **79dp** |
| AQI 条高 / 风力条高 | 12dp / 17dp |

坐标映射（`calculateTempPoint`，`:196-200`）：

```
x = index * 26dp
y = tempBaseBottom - (temp - minTemp)/(maxTemp - minTemp) * (tempBaseBottom - tempBaseTop)
```

`minTemp/maxTemp` 由 `setHourItems(list, a1, max, min)` 传入（`:607-660`），即取当天 `high/low`，**不是** 24 条点位的实际极值（实测 24 条为 1℃–8℃，而曲线按当天 3–10℃ 拉伸）。

贝塞尔控制点（`calculateControlPointCoordinate`，`:150-172`）：

```java
m1 = mid(p1,p2); m2 = mid(p2,p3);
k1 = |p2-p1| / (|p2-p1| + |p3-p2|);
k2 = |p3-p2| / (|p4-p3| + |p3-p2|);
t1 = m1 + (m2 - m1) * k1;
t2 = m2 + (mid(p3,p4) - m2) * k2;
c1 = p2 + (t1 - p2) * 0.6;      // 0.6 为过冲抑制系数
c2 = p3 + (t2 - p3) * 0.6;
```
首点用镜像点 `p0 = (x0-step, h/2)`，末点用 `(xLast, h/2)` 补齐（`:107-148`），末尾再复制一个点闭合右侧（`:657`）。

绘制顺序（`onDraw`，`:575-608`）：面积渐变（`LinearGradient`）→ 折线（2dp STROKE）→ 天气图标（同 type 且同昼夜则合并，`f23190d=-1`）→ AQI 条 → 风力条 → 隔列时间文字（`"18:00"` 取后 4 位）→ 温度数字。

昼夜判定（`:409-421`）：用当天 `sunrise/sunset` 的**小时**部分，`hour ∈ [sunriseH, sunsetH)` 视为白天。

### 4.4 15 日折线（`TemperatureView4Detail`）

- 每列宽 `f23095s = (屏宽 - 5dp) / 6`，即一屏 6 天，15 天横向滚动 2.5 屏；曲线控件宽 = `15 * step`，高 185dp（`src/tools/weather/WeatherTrendView.java:164`、`:282`）。
- 坐标（`caculateValues()`，`TemperatureView4Detail.java:120-160`）：

```
step_x  = screenWidth / dayCount;  start_x = step_x/2
start_y = 10dp;  lines_y = 7
step_y  = (screenHeight - 20dp - textPianyi) / 6
span    = maxHigh - minLow
unit    = span / (lines_y - 3)                        // = span/4，上下各留一档
y(t)    = start_y + step_y*5 - ((t - minLow)/unit) * step_y
```
  温度 `<1000` 才画（缺失值用 1000 屏蔽，`:140-148`）。
- 双曲线：高温线用 `#44CBFF`、低温线用 `#FF5454`；**今天之前**的段用 50% 透明版本 `color_50_44CBFF` / `color_50_FF5454`（`onDraw`，`:219-303`）。
- 点位：高温 `weather_icon_point_blue1`（过去 `blue2`），低温 `weather_icon_point_red2`（过去 `red1`），`center` 对齐（`:270-300`）。
- 文字：高温（蓝点）数字画在点上方 `textPianyi/2`，低温（红点）数字画在点下方 `textPianyi`，日期（`f101160a`）画在底部。
- 平滑：与 24h 同一套 `calculateControlPointCoordinate`，`cubicTo`（`:188-215`、`:235-260`）。

### 4.5 40 日折线（`Weather40DayTrendView`）

```java
// src/module/weather/component/widget/Weather40DayTrendView.java:151-161
curve.moveTo(p[i].x, p[i].y);
curve.cubicTo((p[i].x+p[i+1].x)/2, p[i].y, (p[i].x+p[i+1].x)/2, p[i+1].y, p[i+1].x, p[i+1].y);
```

- 纵向比例：`unitVerticalGap = yAxisItemSize / round((maxHigh - maxLow)/2, 0)`（`calculateGap()`，`src/module/weather/component/widget/Weather40DayTrendView.java:70-90`）。
- 轴：只画 3 条横线（`mViewHeight - size*1/2/3`），横轴每个点一条虚线；X 轴只在第 0 个和每 10 个点写日期（`drawAxis()`，同一文件 `:92-144`）。
- 降水标记：`prep==1` 画雨滴 bitmap、`==2` 画雪花 bitmap、否则画灰圆点；Y 轴左上角写「雨雪」、`low°`、`high°`（同上）。
- 选中态：圆角 12dp 详情浮层（`#44CBFF` 背景）+ 虚线指示（`:184-221`）。

### 4.6 昼夜 / 天气背景的选取规则

1. 取今天在 `forecast15` 的下标 `iG = a1.g()`（按 `yyyyMMdd` 匹配，`e0/a1.java:330-345`）。
2. `UtilsManager.checkIsDateOrNight(today)` 判昼夜（`src/manager/UtilsManager.java:1970-1991`）：

```java
if (!today.date.equals(今天yyyyMMdd)) return true;        // 非今天 → 当白天
nowMin   = now.hour*60 + now.minute;
sunriseM = parse(today.sunrise);  sunsetM = parse(today.sunset);
return nowMin >= sunriseM && nowMin <= sunsetM;           // 分钟级闭区间，异常返回 true
```
3. 取图优先级（`WeatherView.setWeatherBg()`，`src/tools/weather/WeatherView.java:750-790`）：

| 时段 | 大图 bg | 动效 dynamic |
| --- | --- | --- |
| 白天 | `observe.day.bgPic` 非空则用，否则 `today.day.bgPic` | 同理 `observe.day.dynamicPic` / `today.day.dynamicPic` |
| 夜间 | `observe.night.bgPic` 非空则用，否则 `today.night.bgPic` | `observe.night.dynamicPic` / `today.night.dynamicPic` |

4. 回调 `WeatherFragment`：设 `mWeatherBgPic` → 下载 → `startStaticFadeAnimation()`（淡入）；同时 `setWeatherBackground(bg, dynamic, isShow)`（`src/module/weather/ui/WeatherFragment.java:269-272`、`:600-615`）。
5. 滚动时按 `mMaxScrollAlphaY` 对背景与顶栏做 alpha 渐变（`src/module/weather/ui/WeatherFragment.java:1065-1080`、`:1475-1485`）。

背景资源实测：`https://file.bjzhaxikj.net/weather_pic_v4/<md5>.png`，**1125×1686**，一套按「天气码 × 昼夜」出图，`dynamicPic` 为同名 `.mp4`（下载后确认为雪地长椅场景插画，无人物）。

### 4.7 人物与动效

| 元素 | 实现 | 证据 |
| --- | --- | --- |
| 人物 | `SpineAnimView` 播 Spine「小丽」：皮肤 `XLSkins.SKIN_NORMAL_01`，待机动画 `ACTION_STANDBY_1..3` 随机；构造入参带当前温度与是否下雨 | `src/module/weather/ui/WeatherFragment.java:614-660`、`h8/a.java:22`、`:58` |
| 骨骼资源 | `assets/xiaoli/xiaoli.atlas|json|png`，运行时 copy 到 `cacheDir/xiaoli/` | `com/badlogic/gdx/backends/android/util/SpineFileUtils.java:30`、`:167`、`:184` |
| 背景动效 | ExoPlayer + TextureView 循环播放静音 mp4，首帧后 180ms 淡入；失败回退静态图 | `src/module/weather/component/widget/WeatherBackgroundView.java:30-48`、`:183-230` |
| 语音气泡 | `Lottie` `audio_playing.json` + TTS | `res/layout/fragment_weather_view.xml:30-55` |
| 雨滴动画 | `WeatherRainAnimView`（仅降雨卡） | `res/layout/view_weather_raining.xml` |
| 卡片展开 | `ValueAnimator` 改 `LayoutParams.height`，330ms | `src/tools/weather/y.java:770` |

### 4.8 日出日落 / 月相

`WeatherSunMoonView.initData(a1)`（`src/module/weather/component/widget/WeatherSunMoonView.java:138-170`）：

| 显示项 | 数据 | 处理 |
| --- | --- | --- |
| 日出/日落时刻 | `today.sunrise` / `today.sunset` | 直接 setText（`showSunInfo`，`:120-140`） |
| 白昼时长 | 同上 | `(sunset - sunrise)` 分钟 → 「X小时Y分」（`strings:calendar_day_duration_title`） |
| 太阳弧 | 同上 | `CalendarSunView.setSunriseTime(sunrise, sunset)` 按当前时刻插值 |
| 月升/月落 | `moon.rise_time` / `fall_time` | 若 `flag != 0` 显示「昨天/明天」小字 |
| 月相名/图 | `moon.name` / `moon.img` | 图走网络（`m.h.a().i(...)`） |
| 今日月相选取 | `a1.Q` 优先，否则 `a1.L` 里 `isToday()` | `WeatherMoonBean.isToday()` 比较日期 |

`WeatherMoonLayout`（未接线）另有「未来 5 天月相横排」，可作为复刻参考（`WeatherMoonLayout.java:56-101`）。

---

## 5. 本地能力

### 5.1 城市管理

| 能力 | 实现 | 证据 |
| --- | --- | --- |
| 城市存储 | **一条 `EcalendarWeatherCache` 记录 = 一个城市**：`IdKey`(cityKey)、`cityName`、`content`(整段天气 JSON)、`date`、`location`(是否定位城市)、`sort`、`poi` | `src/manager/DBManager.java:371-383` |
| 城市列表 | `o4.a.r()` 遍历该表；cityKey 空的记录顺手删掉 | `src/o4/a.java:538-570` |
| 新增 | `AddCityActivity`：定位城市用 `insertToEcalendarWeahterCacheByLocation(..., poi)`，普通城市用 `insertToEcalendarWeahterCache(..., sort, "")` | `src/tools/weather/AddCityActivity.java:444-460` |
| 上限 | **最多 9 个城市**，超出 toast「最多只能添加九个城市哦」 | `src/tools/weather/AddCityActivity.java:545-547`、`res/values/strings.xml:917` |
| 排序 | 拖拽改 `sort` 后 `saveCityListSort()` | `src/manager/WeatherManager.java:107-116`、`:222-226` |
| 广播 | 增删/排序后广播刷新各页与 Widget | `src/manager/WeatherManager.java:227-234` |
| 城市搜索 | `sign/city?type=search&keyword=`（§2.2 实测） | `src/common/e0.java:346-370`、`:444-468` |
| 热门城市 | `sign/city?type=hotV2` → `hot_national[28] + hot_international[12]` | 同上；`src/tools/weather/e.java:261-288` |
| 定位城市 | `sign/city?type=gps&lat&lon&gpstype=gd&t=` 反查 | `src/common/e0.java:363-366` |
| 城市 DB | **无内置城市库**（`assets/` 149 个条目里没有 city 文件） | `ls raw/assets`；见 §2.1 |

### 5.2 定位流程

```
WeatherPageFragment.onResume
  └─ initLocationPermission()                      // 24h 内查过 or 已授权则跳过
       └─ 申请 ACCESS_COARSE/FINE_LOCATION
AMapLocationClient.startLocation()                 // key: ac3ef1d1cca9c09b3f4aba901be3fa25
  └─ onLocationChanged(AMapLocation)
       ├─ 取 adcode / lat / lon
       ├─ sign/city?type=gps&gpstype=gd&t=now       // 反查城市
       └─ 回调 → 列表首个城市 dict.f101111n = poi(街道/建筑名)
ChooseCityActivity.ll_gps 点击 → 以 GPS 城市新建城市页
```

证据：`src/module/weather/ui/WeatherPageFragment.java:540-549`、`src/common/e0.java:34-53`、`:301-330`、`:363-366`、`src/tools/weather/ChooseCityActivity.java:575-590`、`:624-651`、`man:1214-1218`、`man:27-28`、`man:232-233`。

> `weather_check_permission_time` 记录上次申请时间，`z.h()` 用 24h 窗口避免反复弹权限（`src/tools/weather/z.java:103-110`）。

### 5.3 缓存

| 层 | 位置 | 规则 | 证据 |
| --- | --- | --- | --- |
| 磁盘 | `EcalendarWeatherCache.content` | 整段 JSON + 写入时间戳 + cityName + poi | `d7/b.java:111-113` |
| TTL | `l0.j0()` | 默认 `21600000ms`(6h)，服务端配置项 #20 可覆盖 | `src/common/l0.java:789-795` |
| 读 | `d7.b.a(ctx, cityKey)` | 按 key 查 → 查不到取任意一条 → 若 `D[0].date` 含「日」字（旧版格式化日期的脏数据）则返回 null 强制刷新 | `d7/b.java:45-90`、`res/values/strings.xml:3225`（`str_day="日"`） |
| 内存 | `ApplicationManager.i0()` | 当前城市 `a1`，详情页/环境页/降雨页直接读 | `src/common/ApplicationManager.java:1766-1768`、`Weather15dayDetailActivity.java:288`、`EnvironmentStatusActivity.java:329-333` |
| 空态 | 无城市 → `weather_empty_layout` + 「选择城市」 | `src/module/weather/ui/WeatherPageFragment.java:1066-1078` |

### 5.4 刷新

| 触发 | 行为 | 证据 |
| --- | --- | --- |
| 下拉 | `WeRefreshRecyclerView` → fragment 的 `onRefresh` | `src/module/weather/ui/WeatherFragment.java:588-596` |
| 定时检查 | 城市名变化 或 `now - 上次成功 > 300000ms` → 刷新 | `src/tools/weather/WeatherView.java:435-441` |
| 成功后 | `l0.T0(now)` + 落库 + `handler.sendEmptyMessage(13)` 刷新 Widget | `d7/b.java:124-131`、`WeatherView.java:442-451` |
| 多城市 | 单线程串行（`ThreadPoolExecutor(1,1)`） | `src/manager/GetWeatherInfoManager.java:36-78` |
| 首次 | `setCity()` 里 500–700ms 随机延迟后再拉，避免多页齐发 | `src/tools/weather/WeatherView.java:1020-1030` |

### 5.5 「开启提醒」

| 行为 | 实现 | 证据 |
| --- | --- | --- |
| 非 VIP 点「开启提醒」 | 弹窗「开启提醒需要 VIP」→「充值开通」→ `UserVipActivity` | `Weather40DayView.java:89-101` |
| VIP 点提醒条 | 跳 `RemindSettingActivity` | `Weather40DayView.java:143-155` |
| 开关 | SP `weather_remind_rain` / `weather_remind_anomaly`，默认 true | `src/settings/RemindSettingActivity.java:184-185`、`:478`、`:527` |
| 状态文案 | `通知权限 && (rain \|\| anomaly)` → 「已开启提醒」（棕底），否则「您可开启降雨和天气提醒」（橙底） | `Weather40DayView.java:103-130` |
| 实际提醒 | **服务端推送**，按两个开关 + `w_rain_city_key` / `w_abnormal_city_key` 过滤 | `r4/b.java:790-800` |

> 结论：客户端**不注册本地闹钟、不轮询**。复刻若无推送，需要用 WorkManager 定时拉 `minute_precipication` + `alarms` 自行发通知。

### 5.6 预警

`alarms[]` 非空时今日卡显示 `RollingLayout` 滚动条（`weather_alarm_rolling_view`），点击按 `u0.f101295a` 分流：1 → `WeatherAlarmActivity`、3 → `WeatherRainDetailActivity`、其他 → `WeatherAnomalyActivity`（`src/tools/weather/y.java:252-266`、`:788-793`）。

---

## 6. 复刻要点

### 6.1 接口替代

| 目标 | 原字段 | Open-Meteo | 和风天气 |
| --- | --- | --- | --- |
| 实时 | `observe.*` | `current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,wind_direction_10m` | `/v7/weather/now` |
| 24h | `hourfc[]` | `hourly=temperature_2m,weather_code,precipitation_probability` | `/v7/weather/24h` |
| 15d | `forecast15[]` | `daily=temperature_2m_max,min,weather_code,sunrise,sunset` | `/v7/weather/15d` |
| 40d | `forecast40[]` + `forecast40_v2` | **无**；只能自算趋势（`up_days`=相邻日高温上升天数） | 付费 `/v7/weather/30d` |
| AQI | `evn` | `air_quality`（欧标，阈值不同，慎用） | `/v7/air/now`（中国 AQI） |
| 生活指数 | `all_life_indexes`(16) + `basic_life_indexes`(2) | 无 → 自算或删 | `/v7/indices/1d?type=0` |
| 月相 | `moon_phases` | 无 → 本地算 | `/v7/astronomy/moon` |
| 限行 | `xianhao` | 无（需自建政策数据） | 无 |
| 背景图 | `observe.day/night.bgPic` | 无 → 自备 1125×1686 插画（按天气码×昼夜） | 无 |

改造方式：保留 `e0.a1` 作为页面唯一数据源，新增一个 Repository 把第三方响应映射成 `a1`（`D/K/H/E/F/G/S/L/I` 六个列表 + 六个标量），**§4 的渲染层完全不用改**。

### 6.2 城市 key

原 App 用中国天气网 cityKey（9 位：`101010100` 北京、`101010200` 海淀）。复刻建议自建 `city(code, name, prov, lat, lon, pinyin)` 表（~3000 条），`code` 兼容旧数据、`lat/lon` 走新接口；GPS 逆地理用系统 `Geocoder` 或高德 Web API（注意合规与配额）。

### 6.3 图表组件

| 图表 | 原实现 | 建议 |
| --- | --- | --- |
| 24h 曲线 + AQI/风力条 | 单 `View` 自绘，26dp/列，横向 `CustomHorizontalScrollView` | 自绘。图表库难把曲线/图标/色条/时间轴对齐到同一坐标系 |
| 15 日曲线 | 曲线 `View` 与「每日一列」`LinearLayout` **分层叠放** | 同样分层；列宽必须等于曲线 `step_x`（屏宽/6），否则点位错位 |
| 40 日曲线 | 单 `View` + 选中浮层 | 自绘 + `GestureDetector` 取最近点 |

若用 MPAndroidChart：`LineChart` 用 `mode=MONOTONE`（`CUBIC_BEZIER` 会过冲，原实现的 0.6 系数就是为了抑制过冲）。

### 6.4 动效

| 原动效 | 低成本替代 |
| --- | --- |
| 背景静态图淡入（180–300ms） | `ValueAnimator` alpha |
| 背景 mp4（ExoPlayer+TextureView） | 保留，但必须有静态图 fallback |
| Spine「小丽」 | Lottie / APNG 序列帧 / 静态立绘 + 呼吸缩放（scale 1.0↔1.02，3s 循环） |
| 雨卡展开（330ms，改高度） | `ValueAnimator` |
| 下拉刷新 | `SmartRefreshLayout`（原 App 也是它） |
| 预警跑马灯 | `RollingLayout` 或 `ViewFlipper`（3s） |

### 6.5 坑（按概率排序）

1. **`hourfc[].wthr` 是温度不是天气文本**（`Today24HourView.java:626`）。造数据按「wthr=温度数字，type_desc=文本」。
2. `shidu` / `humidity` **已带 `%`**，别再拼（`y.java:554-556`）。
3. `forecast15` 有 **16 条，第 0 条是昨天**；取今天必须按日期查（`a1.g()`），不能取 `[0]`。
4. 40 日数组**没有 humidity/comfort/uv**（`aqi` 有解析，`d7/b.java:298-300`），所以 40 日详情页不能显示湿度/舒适度/紫外线，只能显示温度、降水标记与 AQI。
5. `wp_max` 实测 17 而 `wp="1级"`，语义**未确认**，别当等级显示。
6. 24h 必须做「同 type 且同昼夜图标合并」，否则 24 个图标挤成一排（`Today24HourView.java:635-641`）。
7. AQI 用**中国标准**（50/100/150/200/300）。Open-Meteo 的欧洲 AQI 阈值不同，直接用会整体偏大、色阶全错。
8. 日出日落是 `HH:mm` 字符串，白昼时长要防负值/跨天；极昼极夜需兜底。
9. 月相 `rise_time_flag/fall_time_flag` ∈ {-1,0,1} 要显示「昨/今/明」。
10. 全部日期/时间均为**东八区本地时间**，`date` 无时区信息；接 UTC 数据源要显式 `timezone=Asia/Shanghai`。
11. 背景必须 3:4.5（1125×1686）按 `centerCrop`，并用代码里的 `min(屏高-202dp, 屏宽*562/375)` 算高度，否则插画主体被裁。
12. Android 13+ 别忘了 `POST_NOTIFICATIONS`，否则「开启提醒」永远显示未开启。

---

## 7. 与截图对照

| 截图元素 | 数据来源 | 渲染位置 | 证据 |
| --- | --- | --- | --- |
| 「海淀区  创富大厦」 | 本地 DB `cityName` + `poi`（`meta.city` 是「北京市」，不是这个） | `weather_city_txt`，格式 `%1s  %2s` | `WeatherPageFragment.java:1113-1117`、`DBManager.java:371-383` |
| 城市名左侧「＋」 | 静态 `weather_icon_tianjia`（添加城市） | 同上 `drawableStart` | `fragment_weather_page.xml:66` |
| 右侧「分享」 | 静态入口 | `llWeatherShare` | `fragment_weather_page.xml:117-146` |
| 「定位」图标（若确有） | 未在天气页找到；定位入口在 `ChooseCityActivity.ll_gps` | — | `ChooseCityActivity.java:575-590`（**未确认**） |
| 大字温度 8° | `observe.temp`，并钳制在 `forecast15[today].high/low` 区间内 | `tv_nowtemp`，字号 60/75sp 按屏宽 | `y.java:474-500`、`:972-986` |
| 「晴」 | `observe.wthr`（昼夜不一致时用 `day/night.wthr`） | `tv_nowweather` | `y.java:460-473`、`:502-510` |
| 「优19」 | `evn.aqi_level_name + " " + evn.aqi` | `tv_aqi_tag` + `aqi_bg_new_*` | `y.java:540-550` |
| 「西北风2级」 | `observe.wd + observe.wp` | `tv_feng` | `y.java:551-564` |
| 「湿度20%」 | 「湿度」+ `observe.shidu` | `tv_shidu` | `y.java:553-559` |
| 夜景插画 | `observe.night.bgPic`（或当天 `night.bgPic`） | `WeatherBackgroundView` | `WeatherView.java:750-790` |
| 人物 | Spine「小丽」`assets/xiaoli/xiaoli.atlas` | `SpineAnimView` | `fragment_weather_view.xml:22-29`、`WeatherFragment.java:614-660` |
| 今天/明天卡（11/2℃ 晴、10/0℃ 晴转多云） | `forecast15[today]` / `[today+1]` 的 `high/low`、`day.wthr`/`night.wthr`、`aqi` | `temp_today_txt`/`tv_temp_range`/`today_weather_type_*`/`today_weather_aqi_txt` + `tom_*` | `weather_today_view.xml:101-236`、`y.java:501-530` |
| 穿衣指数 / 雨具指数 | **`basic_life_indexes[]`**：实测 `[穿衣指数 较冷, 雨具指数 不需要]` | `WeatherLifeTipView`（`a1.F`，两条并排，雨/伞相关标题用蓝色） | `WeatherView.java:624`、`WeatherLifeTipView.java:170`、实测 |
| 24 小时折线 | `hourfc[]` 24 条 | `Today24HourView` | `Today24HourView.java:607-660` |
| 空气质量条（黄） | `hourfc[].aqi` / `aqi_level_name` | `drawAqiBar()`，颜色 `d1.b(aqi)` | `Today24HourView.java:201-228` |
| 风力条（灰） | `hourfc[].wp`（连续同值合并一段） | `drawWindLevelBar()` | `Today24HourView.java:229-250` |
| 15 日预报 | `forecast15[]` | `TemperatureView4Detail` + 每日一列 | `weather_trend_view_item_up.xml:7-107`、`WeatherTrendView.java:396-403` |
| 未来 40 日趋势 | `forecast40[]` + `forecast40_v2`（`up_days/down_days/rain_days/snow_days`） | `Weather40DayView` 摘要 / `Weather40DayTrendView` 详情页 | `Weather40DayView.java:186-220`、`WeatherForecastActivity.java:383-396` |
| 「开启提醒」 | 纯 UI 状态：`通知权限 && (两个 SP 开关)` | `tvOpenNotice` / `clVipWeatherNotice` | `view_weather_40_day_trend.xml:162-220`、`Weather40DayView.java:103-130` |
| 高级功能（台风、周报）VIP | VIP 判定 `module.main.a.h().y()`；数据 `/typhoon`、`/weekly_board` | `WeatherSeniorFuncView`（`view_weather_typhoon.xml`：`typhoon_*` + `weekly_*`） | `WeatherSeniorFuncView.java:36-63`、`view_weather_typhoon.xml:46-118` |
| 生活服务宫格 16 项（限行尾号、约会、运动、骑行、钓鱼、紫外线、晾晒、心情、舒适度、旅游、洗车、晨练、感冒、过敏、污染、中暑） | **`all_life_indexes[]` 实测正是这 16 项**（[0] 原为「路况指数」，被 `xianhao[today]` 覆盖成「限行尾号 4,9」） | `WeatherIndexView`，`GridLayoutManager(ctx, 4)`，`subList(0,16)` → **4×4**（非 4×5） | `WeatherIndexView.java:195`、`:200-252`、实测响应顺序 |
| 宫格图标 | `e1.ext.icon` 网络图；本地兜底 `zs_ic_*` | `WeatherIndexAdapter` | `WeatherIndexAdapter.java:20`、`z.java:54-93` |
| 日出日落月相 | `forecast15[today].sunrise/sunset` + `moon_phases[today]` | `WeatherSunMoonView` | `WeatherSunMoonView.java:87-170` |
| 页脚「天气信息来自彩云天气」 | `source.title`（实测「彩云天气」） | `SourceView.tv_from` | `SourceView.java:53-62`、`strings.xml:3917`、实测 |
| 底部 4 Tab | `MainTabLayout` | — | 见 `05-mine-and-shell.md` |

---

## 8. 未确认

1. `l0` 配置项 #20（缓存 TTL）的服务端下发接口与取值（只见读取处）。
2. `wp_max` 语义（实测 17 vs `wp="1级"`）。
3. `source.icon` 实测为空串；页脚只显示文字。
4. `libEcalendarLib.so` 中哪个 hex 串是 `99817749` 对应的 `APP_SECRET`（native 分支）。
5. 截图中若存在独立「定位」按钮，其布局未找到。
6. `indexes[]` 顶层数组（实测与 `basic_life_indexes` 内容重复）在代码中未见解析。
7. `Weather15dayDetailActivity` 只确认了数据源（内存 `a1`），未逐 View 展开。
8. `WeatherMoonLayout`、`WeatherMainCardView`、`WeatherCalendarView` 是否被其它构建/AB 版本启用，未确认（本包内为未接线/日历页组件）。
