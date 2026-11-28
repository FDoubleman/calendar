# 05 - 「我的」Tab 与四 Tab 外壳 / 导航框架

- 目标 APK：中华万年历 v10.1.0（`cn.etouch.ecalendar`），jadx 反编译产物为唯一事实来源。
- 分析范围：主容器（MainActivity）、底部 Tab 栏（MainTabLayout 及其子 View）、「我的」页（MineFragment + MineHeaderView）、相关数据/登录结构。
- 只读分析，未修改 `jadx_out/`。

## 证据路径缩写

| 缩写 | 实际路径 |
| --- | --- |
| `src/` | `jadx_out/sources/cn/etouch/ecalendar/` |
| `res/` | `jadx_out/resources/res/` |
| `man/` | `jadx_out/resources/AndroidManifest.xml` |

> 行号均指 jadx 反编译后的 Java 文件行号或解码后的 XML 行号，可直接 `grep -n` 复核。
> 反编译存在混淆（`a`/`k`/`c` 等类名），本文只记录「能读到的事实」，无法确认的一律标 **未确认**。

---

## 0. 结论速览

1. 外壳是**单 Activity + 多个常驻 Fragment 的 show/hide 切换**，没有 ViewPager：`MainActivity` 在 `R.id.content`（FrameLayout）里按需 `add`、之后 `show/hide`（`src/module/main/ui/MainActivity.java:3876-4020`、`hideAllFragment` 在 `:3086`）。
2. 底部 Tab 是**完全自定义的 LinearLayout**（`MainTabLayout extends LinearLayout`），不是 BottomNavigationView，也不是 TabLayout（`src/module/main/component/widget/maintab/MainTabLayout.java:24`）。
3. 常态只有 **4 个视觉 Tab**：日历、黄历、天气、我的。Tab 集合常量是 `sVipIndexTabs = {0,1,8,2,4}`，其中 `8` 是「音频播放」Tab，默认 `GONE`，只有语音播放可用时才出现（`MainTabLayout.java:41`、`:193-203`、`:240-247`）。
4. 默认态 Tab 的图标/文字资源 **是「文字位图」PNG**（`tab_button_calendar.png` = 105×57px，深灰 #333333 的「日历」二字；`_selected` 版是纯白文字），选中时在文字后面铺一颗 **#D03D3D 的红色胶囊**（`res/drawable-xxhdpi/tab_button_calendar*.png` 实测像素；`src/module/main/component/widget/maintab/CalendarTabView.java:157-200`）。
5. 「我的」页是 **一个 RecyclerView + 单 Header（MineHeaderView）**：截图里的头部、VIP 卡、三列数据卡、Banner、常用工具宫格全部在 `res/layout/layout_mine_header_view.xml` 里（1-667 行），由 `MineHeaderView` 填数据（`src/tools/find/component/widget/MineHeaderView.java`）。

---

## 1. 应用外壳

### 1.1 启动链

| 环节 | 类/资源 | 说明 | 证据 |
| --- | --- | --- | --- |
| Application | `cn.etouch.ecalendar.common.ApplicationManager` | 全局上下文 `ApplicationManager.J` | `man:264`、`src/common/ApplicationManager.java` |
| LAUNCHER Activity | `cn.etouch.ecalendar.ECalendar` | 透明状态栏 + LoadingView + 开屏广告/权限引导，是真正的桌面入口 | `man:371-384`；`src/ECalendar.java:38`、`:338-360` |
| 别名入口 | `ECalendar.LauncherOne/Two/Three`（`targetActivity=ECalendar`） | 多图标/多渠道别名 | `man:388-434`、`man:2666-2672` |
| 主界面 | `cn.etouch.ecalendar.module.main.ui.MainActivity` | `launchMode=singleTask`、竖屏、`Theme.IOSched` | `man:453-462` |

`ECalendar` 继承自 `EFragmentActivity`（`src/ECalendar.java:38`），自身不做业务，`onCreate` 里 `setContentView(loadingView)` 后由加载流程跳到 `MainActivity`（`src/ECalendar.java:338-360`）。

`EFragmentActivity` 是所有 Activity 的基类，提供：主题背景（`setThemeOnly`）、手势返回（`MyGestureView`）、应用锁（`PassLockView`）、公共 sp（`l0 myPreferences` / `m0 myPreferencesSimple`）、`close()/finish()` 等（`src/common/EFragmentActivity.java:35-60`、`:154-213`）。

> `ECalendar.java` 与 `EFragmentActivity.java` 的名字具迷惑性：**`ECalendar` 不是日历 Fragment，而是启动 Activity**；**日历 Fragment 是 `ECalendarFragment`**（`src/ECalendarFragment.java`）。任务描述中的「ECalendar」指前者。

### 1.2 主容器布局（`res/layout/main_tab_layout.xml`）

```
ConstraintLayout(main_parent_layout)
├── FrameLayout rl_bg                 // 主题/皮肤背景，:7-11
├── MainDropPicLayout main_drop_pic_layout   // 下拉「小图」入口，默认 gone，:12-16
├── RelativeLayout content            // ★ Fragment 容器（R.id.content），:17-21
├── FrameLayout fl_full_screen        // 全屏浮层，默认 gone，:22-26
├── MainTabLayout main_tab_layout     // ★ 底部 Tab 栏，高 60dp，:27-33
├── ConstraintLayout cl_ai_xiaoli     // AI 小鲤悬浮头像 + 红点，默认 gone，:34-59
├── TextView tvAiRedPoint             // AI 红点数字，默认 gone，:60-71
├── Guideline(0.4)                    // :72-77
└── ConstraintLayout cl_voice_room    // 语音房 Tab 浮层（SVGA），默认 gone，:78-112
    + ConstraintLayout clVoiceRoomTag // 语音房气泡标签，默认 gone，:113-170
```

要点：

- `content` 是**唯一的 Tab 内容容器**，`MainActivity` 用 `add(R.id.content, fragment, tag)` 挂 Fragment（`src/module/main/ui/MainActivity.java:3889` 等）。
- Tab 栏与内容区**不是** ConstraintLayout 约束联动，内容区靠 `fragment_mine.xml` 自己的 `layout_marginBottom=50dp` 让位（见 §3）。
- `main_tab_layout` 高度硬编码 `60dp`（`:30`），与内部 `common_len_125px = 60dp` 一致（`res/values/dimens.xml`）。

### 1.3 Tab 切换机制（无 ViewPager）

`MainActivity` 字段：`private String mCurrentTab = "";`（`:195`），监听器实例 `private MainTabLayout.b mMainTabSelectListener = new k();`（`:210`）。

调用链：

```
MainTabLayout.onClick(view)                       // MainTabLayout.java:342
  └─ onViewClicked(view, true, false)             // :379 / :521
      └─ setCurrentTab(TAG_x, ...)                // :480
          └─ mMainTabSelectListener.c(tag, z10, z11, i10)   // :514-517
              └─ MainActivity.k.c(tag, ...)       // MainActivity.java:812 (class k)
                  └─ showFragment(tag, tag, z11)  // :3876
                      └─ hideAllFragment(tx); add/show; addToBackStack(null); commitAllowingStateLoss()
```

`showFragment` 的每个分支结构一致（以「我的」为例，`MainActivity.java:3949-3972`）：

```java
case "findFragment":
    k.b(this, trans, false);                       // 状态栏/背景
    MineFragment mineFragment = this.mMineFragment;
    if (mineFragment != null) {
        mineFragment.setMainPageListener(this.mainPageListener);
        this.mMineFragment.updateRecentUnReadNum(this.chatImMsgUnreadCount);
        tx.show(this.mMineFragment);              // 已存在 → show
    } else {
        MineFragment f = new MineFragment();      // 首次 → new + add
        this.mMineFragment = f;
        f.setMainPageListener(this.mainPageListener);
        this.mMineFragment.updateRecentUnReadNum(this.chatImMsgUnreadCount);
        tx.add(R.id.content, this.mMineFragment, TAG_MINE);
    }
    break;
```

`hideAllFragment(tx)` 先对所有已知 Fragment `hide()`；若对应字段为 null，则 `findFragmentByTag(...)` 取回后 **`remove()` 并置空**（`MainActivity.java:3086-3170`）。这段是「进程被杀后重建」的补偿逻辑：字段为 null 但 FragmentManager 里还留着旧实例时直接 remove，避免重复 add。

**懒加载结论**：Fragment 只在**第一次被点击时创建**（`new + add`），此后仅 `show/hide`，View 不销毁，状态天然保留；`hideAllFragment` 的 `remove` 分支只在字段丢失（重建）时触发。

**默认 Tab**：`init()` 读取 intent extra `currentTabPosition`，缺省 `TAG_CALENDAR`，最后 `mMainTabLayout.jumpCurrentTab(string, true)`（`MainActivity.java:1949-1976`）。

**当前 Tab 去重**：`k.c()` 里每个分支都先比较 `mCurrentTab` 与目标 tag（`MainActivity.java:857-952`），相同则不再走 `showFragment`；对日历 Tab 还有「再次点击 → 回到今天 / 弹日历模式选择」的特例：

```java
case "eCalendarFragment":
    if (!h.c(mCurrentTab, TAG_CALENDAR) || eCalendarFragment == null) { ... showFragment ... }
    else {
        if (!eCalendarFragment.scrollToCalendar() && z10) showCalendarModeSelect();
    }
```

（`MainActivity.java:884-900`；`showCalendarModeSelect()` 在 `:3803`）

### 1.4 状态保存

- `MainActivity` **没有覆写** `onSaveInstanceState/onRestoreInstanceState`（全文件 grep 无命中）。
- 重建依赖：① `showFragment` 用固定 tag（`eCalendarFragment`/`huangLiFragment`/`weatherFragment`/`findFragment`…，`MainTabLayout.java:34-40`）；② `hideAllFragment` 的 `findFragmentByTag` 补偿；③ `mCurrentTab` 回到 `""`，由 `init()` 重新 `jumpCurrentTab(默认/extra)`。
- 每次切换都 `addToBackStack(null)`（`MainActivity.java:4011`，`commitAllowingStateLoss()` 在 `:4012`），即**回退栈会随切换增长**；未见主动 `popBackStack`。返回键行为 **未确认**（`MainActivity` 未覆写 `onBackPressed`，基类 `EFragmentActivity` 中也未读到针对 Tab 的处理）。

### 1.5 各 Tab 的生命周期与刷新事件

| Tab | Fragment（tag） | 首次展示 | 切回时刷新 / 隐藏时暂停 | 证据 |
| --- | --- | --- | --- | --- |
| 日历 | `ECalendarFragment`（`eCalendarFragment`） | `add` | `onHiddenChanged(false)` → `doOnResume(true)`；`true` → `doOnPause(true)` | `src/module/main/ui/MainActivity.java:3882-3900`；`src/ECalendarFragment.java:2630-2640` |
| 黄历 | `HuangLiFragment`（`huangLiFragment`） | `add` | `onHiddenChanged` → presenter `handleFragmentHiddenChanged` | `MainActivity.java:3902-3915`；`src/module/main/ui/HuangLiFragment.java:273-276` |
| 天气 | `WeatherPageFragment`（`weatherFragment`） | `add` | `onFragmentShow(boolean)` → 内部 `WeatherFragment.handlePageShow(false)`；`onFragmentHide()` → `handlePageHide()` | `MainActivity.java:3916-3928`；`src/module/weather/ui/WeatherPageFragment.java:839-880` |
| 我的 | `MineFragment`（`findFragment`） | `add` | `onHiddenChanged` → `d.handleFragmentHiddenChanged` → `onFragmentHide()/onFragmentShow()` | `MainActivity.java:3949-3972`；`src/module/mine/ui/MineFragment.java:776-800`、`:886-890` |

补充事实：

- **切到天气时的专属事件**：`MainTabLayout.onClick` 在天气分支里先回调 `b.a("tab")`，`MainActivity.k.a()` 把 `weatherFrom="tab"` 写进 Intent（`MainTabLayout.java:353-359`；`MainActivity.java:816-826`）。这用于天气页的来源埋点/行为记录，不是数据刷新。
- **切到日历/天气/黄历时的行为埋点**：`k.c()` 开头根据目标 Tab 触发 `AutomaticPopupManager.behavior(PopupBehavior.CALENDAR_TAB_VISITED / WEATHER_TAB_VISITED / ALMANAC_TAB_VISITED)`（`MainActivity.java:830-844`）。
- **我的 Tab 每次切回都会同步未读数**：`showFragment` 的 `findFragment` 分支调用 `updateRecentUnReadNum(chatImMsgUnreadCount)`（`MainActivity.java:3955-3960`），MineFragment 再转发给 Header（`src/module/mine/ui/MineFragment.java:1223-1229`）。
- **登录态变化广播**：`@Subscribe onEvent(a5.g)` → 各 Fragment `handleUserLoginChanged()` + `mMainTabLayout.refreshTabOnLogin()`（`MainActivity.java:4033-4060`），其中刷新的是音频 Tab 的登录态（`MainTabLayout.java:400-405`）。
- **onNewIntent 的 Tab 跳转协议**：`intent.getIntExtra("jumpToTab", 0)`：`0=日历, 2=我的, 3=?(先尝试 handleMainTabJump 否则日历), 4=工具, 5=今日, 6=日历并 firstTabClick, 7=VIP, 8=音频`（`MainActivity.java:3497-3590`）。
- **onResume 的主题回刷**：`isNeedSetBg` 为真时重设背景并 `jumpCurrentTab(mCurrentTab, false)`（`MainActivity.java:3706-3719`）。

---

## 2. 底部 Tab 视觉规格

### 2.1 结构与尺寸

`res/layout/layout_main_tab.xml`（MainTabLayout 的自身布局，由构造函数 inflate，`MainTabLayout.java:552`）：

| 元素 | id | 尺寸 | 说明 |
| --- | --- | --- | --- |
| 根 | — | `@dimen/common_len_125px` = **60dp** 高 | `layout_main_tab.xml:2-4` |
| 白底条 | `tab_bg_view` | 高 `@dimen/dimen_50_dp` = **50dp**，贴父底部 | `:5-10`，`:417` 里被涂成 `@color/white` |
| 顶部分割线 | `tab_line_view` | 高 **1px**，色 `@color/color_e6e6e6` = `#e6e6e6` | `:11-16` |
| Tab 容器 | `tab_content_layout` | `match_parent`，横向 LinearLayout | `:17-21` |

外层 `main_tab_layout.xml:27-33` 又把 MainTabLayout 设为 **`match_parent × 60dp`**，贴父底部。

每个 Tab 是**等权 LinearLayout 子 View**（`weight=1`，`MainTabLayout.java:209-211`、`:233-239`），每个 Tab 自身是 `RelativeLayout`，高度同样 60dp（`res/layout/layout_main_tab_calendar.xml:4`）。内部布局（以日历为例）：

| 元素 | id | 尺寸/位置 | 证据 |
| --- | --- | --- | --- |
| 本地态容器 | `calendar_local_layout` | `match_parent × 50dp`，贴底 | `layout_main_tab_calendar.xml:46-50` |
| 选中底片 | `calendar_local_view` | `112×64px` = **54×31dp**，居中 | `:51-56` |
| 切换角标 | `calendar_change_view` | `26×26px`=12.5×12.5dp，`gone`，`tab_icon_qiehuan` | `:57-66` |
| 文字位图 | `calendar_local_img` | `75×40px` = **36×19dp**，居中 | `:67-72` |
| 网络皮肤容器 | `calendar_net_layout` | 宽 50dp，含 TextView + ETNetworkImageView | `:5-45` |

`mine` 的同构布局见 `res/layout/layout_main_tab_mine.xml`（底部 `mine_local_img` + 角标 `mine_local_point_view`，`:61-101`）。

### 2.2 Tab 图标/文字资源

| Tab | 普通态 | 选中态 | 实际像素（drawable-xxhdpi） |
| --- | --- | --- | --- |
| 日历 | `tab_button_calendar` | `tab_button_calendar_selected` | 105×57 px（= 35×19 dp@3x） |
| 黄历 | `tab_button_huangli` | `tab_button_huangli_selected` | 105×57 px |
| 天气 | `tab_button_tianqi` | `tab_button_tianqi_selected` | 105×57 px |
| 我的 | `tab_button_mine` | `tab_button_mine_selected` | 105×57 px |
| 今日（未在 4 Tab 集合内） | `tab_button_today` | `tab_button_today_selected` | — |
| VIP（未在 4 Tab 集合内） | `tab_button_vip` | `tab_button_vip_selected` | — |

资源绑定：`CalendarTabView.initRes()`（`CalendarTabView.java:69-74`）、`HuangLiTabView.java:61-62`、`WeatherTabView.java:61-62`、`MineTabView.java:70-71`。

**关键实测事实**（用 PIL 统计像素）：

- 普通态主色 `rgba(51,51,51,255)` = `#333333`；
- 选中态主色 `rgba(255,255,255,255)` = `#FFFFFF`。

也就是说：**默认皮肤下 Tab 栏只有「文字」，没有图标字形**；「日历 / 黄历 / 天气 / 我的」四个词本身就是 PNG 位图（`read_image` 已确认字形）。这解释了为什么布局里本地分支没有 `TextView`。

### 2.3 选中态：红色胶囊 + 白字

默认皮肤（非网络皮肤、非 VIP 皮肤）路径：`CalendarTabView.setTabStatus(boolean selected, boolean netTheme, boolean hasNetRes)`（`CalendarTabView.java:157-200`）：

```java
if (!z11) {                                   // 没有网络皮肤
    if (z10) {                                // 选中
        mCalendarTxt.setTextColor(i0.B);      // 网络布局的 TextView（本地态下该布局隐藏，颜色只是顺带同步）
        mCalendarLocalImg.setImageBitmap(mLocalTabBitmapSelected);   // 白色文字图
        mCalendarLocalView.setVisibility(0);
        mCalendarLocalView.setImageResource(R.drawable.trans);
        UtilsManager.setViewRoundBg(mCalendarLocalView,
            getResources().getDimensionPixelSize(R.dimen.common_len_32px)); // 15dp 圆角
    } else {
        mCalendarTxt.setTextColor(color_666666);
        mCalendarLocalImg.setImageBitmap(mLocalTabBitmapNormal);     // 深灰文字图
        mCalendarLocalView.setVisibility(8);
    }
    ...
}
```

- 圆角值：`@dimen/common_len_32px` = **15dp**（`res/values/dimens.xml`）。
- 胶囊底色：`UtilsManager.setViewRoundBg` 内部用 `i0.B`（`src/manager/UtilsManager.java:4905-4908`）。
- 绘制顺序：`layout_main_tab_calendar.xml` 里 `calendar_local_view`（:51）在 `calendar_local_img`（:67）之前，RelativeLayout 后绘者在上 → **红胶囊在下、白色文字位图在上**。
- 选中色常量：`public static int B = Color.rgb(208, 61, 61);` → **#D03D3D**（`src/common/i0.java:87`）。该值同时是全局主题色（`我的` 头部、白卡描边等都用它）。

### 2.4 网络皮肤 / VIP 皮肤分支

`MainTabLayout.setCurrentTab()` 给每个 Tab 传 4 个参数：`selected / isUseNetTheme / hasNetCommonTabRes / isUseVipTheme`（`MainTabLayout.java:480-518`）。

- `initNetThemeChange()`：读 sp 主题串，若以 `bg_skin_` 开头则尝试从网络皮肤包取 `skin_ico_menubar_common.png`、`skin_vip_tab.png`（`:310-330`）。
- 网络皮肤存在时用 `skin_ico_menubar_calendar_selected.png` 等（`CalendarTabView.java:119-131`），并用 `UtilsManager.getColorBitmap()` 把资源染成主题色（`:180-190`）。
- 底部背景：`setBottomTabBg()` 无皮肤 → 白底 + 显示 1px 顶线；有皮肤 → 平铺 `skin_img_menubar_bg.png` 且隐藏顶线（`:414-435`）。

> 复刻时这一层可全部省略：默认皮肤 = 白底 + 1px #e6e6e6 顶线 + 文字位图（或等价的 12dp 文本）。

### 2.5 文字样式

- 本地皮肤：文字在 PNG 里，字号由图片决定（105×57px 渲染到 36×19dp）。
- 网络皮肤布局里的 `TextView`：`android:textSize="12dp"`，默认色 `#007fbf`，运行时被改成 `i0.B`（选中）或 `color_666666`（未选中），中文网络皮肤半透明分支用 `Color.argb(127, 208, 61, 61)`（`res/layout/layout_main_tab_calendar.xml:10-19`；`CalendarTabView.java:157-200`）。
- 文案资源：`@string/icon28`=「日历」、`@string/icon3`=「黄历」、`@string/note_5`=「天气」、`@string/mine_title`=「我的」（`res/values/strings.xml`；`res/layout/layout_main_tab_huangli.xml:18`、`layout_main_tab_weather.xml:18`、`layout_main_tab_mine.xml:19`）。

### 2.6 角标

| 位置 | 控件 | 规格 | 逻辑 |
| --- | --- | --- | --- |
| 「我的」Tab（本地态） | `mine_local_point_view` | 高 13dp、minWidth 16dp、圆角 16dp、底 `#ff5f57`、1dp 白描边、文字 10dp、`gone` | `res/layout/layout_main_tab_mine.xml:78-100` |
| 「我的」Tab（网络态） | `mine_net_point_view` | 同上，`-5dp` 偏移 | `:37-59` |
| 角标值 | — | `updateTeamChatNum(int)`：`>99` 显示 `99+`，`<=0` 隐藏 | `MineTabView.java:120-140` |
| 触发源 | `MainActivity.updateRecentUnReadNum()` → `mMainTabLayout.updateMineTeamNum(i)` → 仅当 `VoiceRoomAbManger.radioAb` 为真才显示 | `MainActivity.java:3864-3870`；`MainTabLayout.java:459-472` |
| AI 悬浮头像红点 | `icAiRedPoint`（`ic_tab_red_tag` 22×22px）、`tvAiRedPoint`（`bg_tab_red_tag`） | `res/layout/main_tab_layout.xml:49-71` |

天气/黄历/日历 Tab **没有**角标（三个布局里无 point view）。截图中的「60」角标属于**「我的」页头部的消息角标**（见 §3/§8），不是 Tab 栏角标。

---

## 3. 「我的」页结构

### 3.1 `res/layout/fragment_mine.xml` 视图树（46 行）

```
FrameLayout mine_parent_layout  (marginBottom = common_len_105px = 50dp)   :2-7
├── MineRefreshRecyclerView mine_recycler_view  (bg=color_f4f5f7)          :8-12
├── LinearLayout mine_time_top_layout (bg=color_E0433B)                    :13-32
│   └── RelativeLayout (高 common_len_96px = 46dp)
│       └── TextView tool_bar_title_txt  text=mine_title(我的) alpha=0      :21-30
├── ImageView mine_back_top_img (me_btn_top, end|bottom, gone)             :33-40
└── MineFloatAdLayout mine_float_layout (gone)                             :41-45
```

要点：

- 页面**没有** ScrollView，只有一个 `MineRefreshRecyclerView`（下拉刷新 + 单 Header）；`fragment_mine.xml` 用 `marginBottom=50dp` 给底部 Tab 栏（白条 50dp）让位。
- `mine_time_top_layout` 是**滚动后浮现的自定义标题栏**：`MineFragment.setTopBarTranslucent(y)` 把它的背景 alpha 从 0 线性拉到 1，同时 `tool_bar_title_txt` 的 alpha 同步（`src/module/mine/ui/MineFragment.java:600-604`），阈值 `mChangeScrollY = common_len_200px = 96dp`（`:343`）。
- 顶部给状态栏让位：`mTopLayout.setPadding(0, statusBarHeight, 0, 0)`、RecyclerView `topMargin = statusBarHeight`（`MineFragment.java:346-351`）。

### 3.2 Header：`res/layout/layout_mine_header_view.xml`（667 行）

`MineFragment` 在 `initView()` 里 `new MineHeaderView(getActivity())` 并 `adapter.addHeaderView(mHeaderView)`（`MineFragment.java:363`、`:368`/`:382`）。Header 内部 inflate `layout_mine_header_view`（`MineHeaderView.java:339-340`）。

| # | 区块 | 根 id | 关键子 View id | 行号 |
| --- | --- | --- | --- | --- |
| 1 | 头部背景 | `mine_header_parent_layout`（bg `#f4f5f7`） | `mine_header_top_layout`（圆角底部 30px≈14dp，运行时由代码设置） | `:4-13`；圆角见 `MineHeaderView.java:516-518` |
| 2 | 右上装饰图 | — | `@drawable/me_img_wenli`（366×549px） | `:14-19` |
| 3 | 顶栏功能行 | `mine_top_fun_layout` | `mine_search_img`、`mine_msg_layout`(+`mine_msg_txt`)、`mine_setting_txt`、`tvMessageUnreadCount` | `:20-84` |
| 4 | 用户行 | `mine_top_user_layout` | `mine_user_avatar_layout` / `mine_user_avatar_bg_view` / `mine_user_avatar_default_img` / `mine_user_avatar_img` / `sync_data_red` / `mine_user_vip_img` / `koi_carp_badge_iv` / `mine_user_login_layout` / `mine_user_name_txt` / `mine_user_desc_txt` / `mine_homepage_enter_txt`(+`tvMineHomePage`/`vLineHomePage`/`tvAttentionHomePage`) | `:85-239` |
| 5 | 占位 | View 高 `198px` = 95dp | 为 VIP 卡与用户行错位留白 | `:240-243` |
| 6 | VIP 卡 | `mine_vip_card`（CardView, corner 12dp, 无阴影） | `mine_vip_layout`（bg `vip_img_card_mine_bg`）、`mine_vip_open_img`、`mine_vip_guide_title_txt`、`vip_right_first/second/third/forth_txt` | `:245-360` |
| 7 | 三列数据卡 | `mine_act_num_layout`（白卡 `shape_home_card_white_r12`，高 `dimen_68_dp`） | `mine_coin_num_layout`+`mine_coin_num_txt`、`mine_fu_coin_layout`+`mine_fu_coin_txt`、`mine_ask_num_layout`+`mine_ask_num_txt`、`mine_fortune_num_layout`+（鱼图标）+`mine_fortune_content_txt` | `:361-498` |
| 8 | Banner | `mine_banner_layout`（`MineBannerView`，gone，宽高比 `h,345:100`） | `WeBanner` 轮播（`layour_mine_banner_view.xml`） | `:499-508` |
| 9 | 常用工具容器 | `mine_fuc_layout`（纵向 LinearLayout，**代码动态填充**） | 子项为 `MineToolRecyclerView` | `:509-516` |
| 10 | 重要提醒卡（AB 分支 A） | `cl_ugc_num_view`（白卡，上圆角 12dp） | `mine_remind_title_txt`、`mine_add_ugc_layout`(+`mine_add_ugc_img`/`mine_add_ugc_txt`)、`mine_ugc_num_layout` | `:517-582` |
| 11 | 重要日子卡（AB 分支 B） | `cl_import_daily`（gone） | `tv_import_daily_title`、`cl_import_daily_logo`、`fipper_ai_tip`、`mine_import_daily_layout` | `:583-666` |

区块 10 / 11 由 AB 开关 `cn.etouch.ecalendar.module.main.a.h().s()` 二选一（`MineHeaderView.java:342-352`；该开关读 sp `pref_is_ai_version`，`src/module/main/a.java:409-414`）。截图未出现这两种卡，属正常（在工具宫格下方，需滚动）。

### 3.3 列表内容（Header 之下）

`MineFragment.initView()` 按同一 AB 开关走两套 adapter（`MineFragment.java:363-381`）：

| 分支 | LayoutManager | Adapter | 说明 |
| --- | --- | --- | --- |
| `a.h().s() == true`（AI 版） | `CustomLineLayoutManager` | `TimeLineV2Adapter`（`setShowTop(false)`，带 header） | 时光轴流 |
| `a.h().s() == false` | `LinearLayoutManager` | `MineUgcRemindAdapter` | 提醒列表（`item_mine_ugc_view.xml` / `item_mine_ugc_remind_*.xml`） |

刷新/加载：`setEnableRefresh(true)`、`setEnableLoadMore(false)`，下拉回调 `onRefresh(ye.j)` 拉 stats/health/medal/ugc/timeline（`MineFragment.java:351-357`、`:937-960`）；未登录下拉会弹 `PublicLoginDialog`（`remindLogin()`，`:533-548`）。

### 3.4 未登录 vs 已登录

判断函数：`cn.etouch.ecalendar.sync.account.f.b(ctx)` → `sync/i.l()` 非空（`src/sync/account/f.java:15-20`、`src/sync/i.java:113-116`）。

| 元素 | 未登录 | 已登录 | 证据 |
| --- | --- | --- | --- |
| 头像 | `mine_user_avatar_default_img`（`message_head_single`）+ 半透明白圆底 | `mine_user_avatar_img` 加载 `accountPreferences.x()`（`user_logo`，圆形 `DISPLAYMODE.CIRCLE`） | `MineHeaderView.java:441-461` |
| 昵称 | `mine_user_name_txt` = `notice_loginNow` = **「立即登录」** | `mine_user_name_txt` = `accountPreferences.z()` 昵称 | `MineHeaderView.java:691` |
| 副标题 | 布局默认 `invisible`（`android:text=mine_login_tip_title` = 「同步信息至云端」，仅在无接口数据时兜底）；接口返回后显示 `punch_remind`（如「每天记得来打卡哦」） | 同左 | `layout_mine_header_view.xml:176-188`；`MineHeaderView.java:655-662` |
| VIP 头像角标 `mine_user_vip_img` | `gone` | 当 `a.h().y()`（VIP 有效）时 `visible` | `MineHeaderView.java:692-699` |
| 锦鲤徽章 `koi_carp_badge_iv` | `gone`（且接口请求被跳过：`if (f.b()) requestHasMedal()`） | 有 `FortuneMedalBean.pact_img` 时显示 | `MineFragment.java:312-315`；`MineHeaderView.java:641-652` |
| 消息角标 | 显示（本地 sp 计数） | 显示 | 同 §3.2 |
| 三列数据卡 | **显示**，值默认 `0`（`mine_coin_num_txt`/`mine_fu_coin_txt` 的 `android:text="0"`，`mine_ask_num_txt` 为空串） | 显示接口值 | `layout_mine_header_view.xml:383-463` |
| 「主页｜关注」大按钮 | 显示；点击 → `LoginTransActivity` | 点击 → `PerHomepageActivity(fromPage=wode)` | `MineHeaderView.java:569-578` |
| 下拉刷新 | 弹登录框 | 正常刷新 | `MineFragment.java:947-953` |

> 结论：**只有「头像/VIP 角标/锦鲤徽章/用户名/主页跳转目标」随登录态变化；数据卡与工具宫格在未登录时同样渲染**（截图中「0 / 0 / 0」即此表现）。

---

## 4. 「我的」页数据来源

### 4.1 三列数据 + 迎锦鲤

| UI | 字段 | 来源 | 证据 |
| --- | --- | --- | --- |
| 好运值 `mine_coin_num_txt` | `MineUserBean.fortune_coin.total_coin` | 接口 `GET {base}/user/stats`；进入页面先用 sp 缓存 | `src/bean/net/mine/MineUserBean.java:11-15`；`src/tools/find/component/widget/MineHeaderView.java:665-681` |
| 我的福币 `mine_fu_coin_txt` | `MineUserBean.fu_coin.total_fu_coin` | 同上 | 同上 |
| 我的提问 `mine_ask_num_txt` | `MineUserBean.consult.total_question` | 同上 | 同上 |
| 迎锦鲤 `mine_fortune_content_txt` | 固定文案 `mine_wine_koi_carp`=「迎锦鲤」 | 代码写死（`refreshFortune()`） | `MineHeaderView.java:636-638` |
| 迎锦鲤徽章 `koi_carp_badge_iv` | `FortuneMedalBean.pact_img` | 接口（`requestHasMedal()` → `c2.h.y`） | `src/module/mine/presenter/d.java:366-368` |

接口与缓存细节：

- 请求：`a3.c.p(dVar)` → `u0.a.e(..., o0.b.f105601i + "/user/stats", map, MineUserResBean.class, ...)`，`MineUserResBean extends u0.d`（含 `status`/`data`）（`src/a3/c.java:568-573`；`src/bean/net/mine/MineUserResBean.java`）。
- 基址：`o0.b.f105601i = "https://client-lz.rili.cn/lizhi/api"`（正式）/ `"http://test-lz.zhwnl.cn/lizhi/api"`（测试）（`src/o0/b.java:531`）。
- 缓存：`a3.c.e()` 读 sp key **`mine_health_count`**（JSON → `MineUserBean`），页面初始化时先渲染缓存再请求（`src/a3/c.java:303-316`；`src/module/mine/presenter/d.java:334-341`）；请求成功后 `a3.c.q()` 回写该 key（`src/a3/c.java:575-585`）。
- 触发时机：`MineFragment.initData()`（首次可见）、下拉刷新、`onUserVipStatusChange`（`MineFragment.java:305-317`、`:937-960`、`:1029-1035`）。

**打卡副标题**：`GET {base}/life/punch_in/remind`（`src/a3/c.java:561-566`），返回 `MineHealthBean{ public String punch_remind; }`（`src/bean/net/mine/MineHealthBean.java`），直接填入 `mine_user_desc_txt`（`MineHeaderView.java:655-662`）。请求在 `initData()` 中**无条件发起**（不区分登录态，`MineFragment.java:314`），因此未登录也可能显示该文案。

### 4.2 常用工具宫格（`mine_fuc_layout`）

| 问题 | 事实 | 证据 |
| --- | --- | --- |
| 谁渲染 | `MineHeaderView.initMineHeaderView()` → `setMineVipBannerAd(a3.c.l())`，对返回的每个 `List<AdDex24Bean>` `new MineToolRecyclerView(ctx)` 并 `addView` 到 `mMineFucLayout` | `MineHeaderView.java:361`、`:406-418` |
| 配置来源 | **服务端下发优先，本地常量兜底**：`a3.c.l()` 先读广告位 `dynamic_cesuanl` / `dynamic_tool`（`UtilsManager.isYunshiEnable()` 为真）或 `dynamic_cesuan`（否则），解析 `PeacockManager` 的 common AD JSON；全部为空时 `return k()` | `src/a3/c.java:385-412` |
| 本地常量 | `a3.c.k()`：8 个 `AdDex24Bean`（title/actionUrl/iconRes），见下表 | `src/a3/c.java:337-383` |
| 每格 UI | `item_mine_fuc_view.xml`：`ETADLayout fuc_ad_layout` + `ImageView fuc_img`（48dp）+ `TextView fuc_title_txt`（14dp,#222222@60%） | `res/layout/item_mine_fuc_view.xml` |
| 列数/间距 | `GridLayoutManager(4)`；`GridSpaceItemDecoration(4, 16dp, 4dp)` | `src/module/mine/component/widget/MineToolRecyclerView.java:20-30`、`:96-106` |
| 标题 | `tools_txt` 默认 `@string/more_tools_common`「常用工具」；有配置时用 `list.get(0).keyName`（空则回退默认） | `res/layout/layout_mine_tools_list.xml:9-21`；`MineToolRecyclerView.java:90-100` |
| 右侧「更多」 | `tools_more_txt`（`@string/more` + `icon_home_card_more_gray`），点击 → `UtilsManager.jumpToToolsTab()` | `MineToolRecyclerView.java:63-67`；`src/manager/UtilsManager.java:4495-4497` |
| 点击行为 | 整格点击 → `ETADLayout.onClickInner(AdDex24Bean)`（广告/DeepLink 统一入口） | `MineToolRecyclerView.java:46-54`、`:63` |

本地 8 项常量（`src/a3/c.java:337-383`，与截图完全一致）：

| # | 标题 | actionUrl / 跳转 | iconRes |
| --- | --- | --- | --- |
| 1 | 节日节气 | `zhwnl://main/festival` | `tool_festival` |
| 2 | 日期计算 | `zhwnl://tools/calculate` | `tool_calculator` |
| 3 | 吉日查询 | `zhwnl://tools/selectdate` | `tool_ji` |
| 4 | 生理规律 | `zhwnl://tools/femaleperiod` | `tool_shengli` |
| 5 | 历史年代 | `http://yun.zhwnl.cn/history_day_new.html#/index?platform=android&shareType=today_in_history` | `tool_shengli`（复用，疑为配置疏漏） |
| 6 | 许愿花园 | `zhwnl://astro/wish` | `tools_mem` |
| 7 | 桌面插件 | `https://yun.zhwnl.cn/plugin_guide.html?noShare=1` | `tools_desk` |
| 8 | 意见反馈 | `https://yun.zhwnl.cn/customer-service.html?noShare=1` | `tools_feedback` |

`zhwnl://` 协议的统一分发在 `UtilsManager` 的大 `if (str.startsWith(...))` 链里（示例：`zhwnl://ugcDataRecovery` 未登录时跳 VIP 页，`src/manager/UtilsManager.java:1440-1450`），**具体每个 scheme 落到哪个 Activity 未逐一确认**；HTTP 链接走内置 WebView。

### 4.3 Banner（敲木鱼）

- 容器 `mine_banner_layout` 是 `MineBannerView extends ETADCardView`（`src/module/mine/component/widget/MineBannerView.java:20`），内部 `WeBanner` 轮播，`AutoPlayTime=3000`，指示点用 `shape_health_indicator_nornal/select`（`res/layout/layour_mine_banner_view.xml`）。
- 数据：`a3.c.f()` 读广告位 **`my_banner_868`**，过滤 `category=="品牌更名会员活动"` 且非 VIP 场景（`src/a3/c.java:318-336`）；有数据才 `setVisibility(0)`（`MineHeaderView.java:396-403`）。
- 因此「敲木鱼 清杂念 静心神」是**运营下发的 Banner 素材+标题**，不是本地写死。

### 4.4 消息未读数（头部「60」角标）

- 值：`m0.c1()` 读 sp **`messageCenterTotalCount`**（`src/common/m0.java:1635-1637`）；写入 `d4(int,int,int)` / `a(int,int,int)` 三键同写（`:1709`、`:1512-1521`）。
- 渲染：`refreshMessageUnreadCount()`，`>99` 显示 `99+`，`<=0` 隐藏（`gone`）（`MineHeaderView.java:386-393`）。
- 点击消息按钮 → `LifeMessageActivity`，随后 `mMyPreferencesSimple.b()` 清零：`b()` 把三个未读计数一起 `d4(0,0,0)`（`MineHeaderView.java:579-591`；`src/common/m0.java:1566-1569`、`:1708-1710`）。

### 4.5 顶部三个入口

| 控件 | 点击目标 | 证据 |
| --- | --- | --- |
| `mine_search_img`（`mine_icon_search.webp`） | `SearchActivity`（埋点带 `from=2`） | `MineHeaderView.java:592-602` |
| `mine_msg_layout` / `mine_msg_txt` / `tvMessageUnreadCount` | `LifeMessageActivity` | `:579-591` |
| `mine_setting_txt`（`mine_icon_setting.webp`，实为 ImageView） | `SettingActivity` | `:603-606` |

头像/昵称/整行 → 已登录 `UserInfoSettingsActivity`，未登录 `LoginTransActivity`（`MineHeaderView.java:607-616`）；`mine_user_desc_txt` → `HealthClockActivity`（`:617-620`）。
数据卡四项分别 → `MyLuckCoinActivity`、`RechargeFuCoinActivity`、`QuestionListActivity`、`FortuneTaskActivity(showDailyTask=1)`（`:551-568`）。

---

## 5. 登录 / 账号体系

### 5.1 登录入口与方式

- 统一切口：`LoginTransActivity`（`src/module/mine/ui/LoginTransActivity.java:27`），由「我的」页所有未登录点击调用（`MineHeaderView.java:574`、`:610`）。
- `LoginTransActivity.init()`：若 `a.h().w()` 为真 → **运营商一键登录**（`na.a.b()` SDK + `sa.h/sa.g` 回调，`:259-286`），否则直接跳 `RegistAndLoginActivity`（`:208-215`、`:238-257`）。`w()` 返回 `this.f13097a`（`src/module/main/a.java:445-447`）。
- 登录页 `RegistAndLoginActivity`（1446 行）布局里存在：`one_key_layout`（按 `w()` 显隐）、`china_login_layout`、`login_0`…`login_5` 六个第三方槽位 + `iv_login_0..5`、`ll_more`、`login_other_way`（`src/sync/RegistAndLoginActivity.java:789-842`）；并有 `loginWithOauth`、`loginWithXiaomi`、`onDouYinAuthLogin`、`onSsyLogin`、微信/QQ preferences 引用（`:901-930`、`:45-46`）。
- **具体可用第三方列表未确认**（受服务端开关控制，代码里只看到 6 个槽位与若干 SDK 方法）。

### 5.2 登录态与 token 存储

- 登录态：`f.b(ctx)` = `i.b(ctx).l()` 非空；`i.l()` = `getOnePreferences(1, true)`（`src/sync/i.java:113-116`）。
- 账号字段集中在 `SuishenAccountPreferences`（SharedPreferences 包装，530 行）：`user_uid`、`user_phone`、`user_logo`、`userName`、`user_nick`、`user_signature`、`vip_level`、`medalInfo`、`birthTime`、`InviteCode` 等（`src/sync/SuishenAccountPreferences.java:44-497`）。
- **token / 账号票据**：key `user_acctk`（`src/sync/SuishenAccountPreferences.java:383`）。未见名为 `token` 的 key。
- 单点 ID：`m0` sp `lz_id`（`src/sync/account/f.java:11-13`）。

### 5.3 VIP / 支付（只做结构梳理）

| 能力 | 类 | 证据 |
| --- | --- | --- |
| VIP 有效性 | `a.h().y()` = 已登录 && `prefs.H()==1` && `now < prefs.F()`；`F()` 读 sp `vip_expire_date`，`H()` 读 sp `vip_status` | `src/module/main/a.java:462-464`；`src/sync/SuishenAccountPreferences.java:68-80` |
| 「我的」VIP 卡点击 | `UserVipActivity`（`vip_from=wode-touxiang`） | `MineHeaderView.java:621-631` |
| VIP 中心 | `VipCenterActivity`、`UserVipActivity` | `src/module/mine/ui/VipCenterActivity.java`、`UserVipActivity.java` |
| 收银台 | `SsyPayActivity` + `PayMethodDialog`、`VipPaySuccessDialog`、`VipCancelAutoRenewalDialog` | `src/module/mine/ui/SsyPayActivity.java`；`src/module/mine/component/widget/PayMethodDialog.java` 等 |
| 福币充值 | `RechargeFuCoinActivity` | `MineHeaderView.java:566-568` |
| 会员推荐位文案 | `VipRecBean[]` 存 sp key **`vip_guide_list`**（`m0.O1()`），随机取一条；VIP 标题 sp key **`vip_show_str`**（`m0.P1()`） | `MineHeaderView.java:316-336`、`:700-707`；`src/common/m0.java:907-911`、`:958-962` |

VIP 卡四宫格的文案组由 `VipRecBean.code` 决定（`MineHeaderView.java:709-733`）：

| code | 四格文案（strings） | 图标 |
| --- | --- | --- |
| `pure`（`VipRecBean.CODE_PURE`） | 免广告 / 个性皮肤 / 尊贵标识 / 极速启动 | `me_vip_ad` `me_vip_theme` `me_vip_tag` `me_vip_launch` |
| `"weather"` | 雨天提醒 / 天气闹钟 / 台风路径 / 一周天气 | `me_icon_rain` `me_icon_weather` `me_icon_tf` `me_icon_week` |
| `"service"` | **提问咨询 / 国学视频 / 专属客服 / 数据恢复** | `me_vip_ask` `me_vip_video` `me_vip_server` `me_vip_recovery` |
| 无配置 | 免广告 / 个性皮肤 / 尊贵标识 / 极速启动（图标回退 `me_icon_rain`） | `:728-733` |

卡片标题 `mine_vip_guide_title_txt`：无 VIP 时取 `VipRecBean.title`；有 VIP 时取 sp `P1()`，空则 `@string/vip_show_title`「请查看您的会员特权」（`:700-735`）。右侧「立即查看」是图片 `mine_vip_open.png`（222×87px，实测文字「立即查看」），VIP 有效时换成 `mine_vip_privilege`。

---

## 6. 复用能力清单（为复刻「我的」页）

| 能力 | 是否必需 | 轻量实现建议 | 证据/说明 |
| --- | --- | --- | --- |
| 本地计数（消息未读角标） | 必需（截图可见「60」） | 一个 `Int` 状态 + sp/DataStore；`>99 → 99+`、`0 → 隐藏` | `MineHeaderView.java:386-393` |
| 三列数据（好运值/福币/提问） | 必需 | 一个 `data class Stats(luck, fuCoin, question)`；本地假数据或单接口；保留 sp 缓存先渲染后刷新 | `a3/c.java:568`、`:303` |
| 常用工具宫格 | 必需 | **本地常量数组即可**（8 项 title/icon/route），4 列 Grid，`更多` 跳工具页 | `a3/c.java:337-383` |
| 登录占位 | 必需 | 本地布尔 `isLoggedIn`；未登录改文案/头像/跳转，不做真实鉴权 | §3.4 |
| 打卡副标题 | 可选 | 直接本地文案「每天记得来打卡哦」 | 服务端 `punch_remind` |
| 锦鲤徽章 / 照片 | 可省 | 用静态图替代 | `refreshHasMedal` |
| Banner 轮播（敲木鱼） | 可选 | 一张静态卡片图即可 | `a3.c.f()` 广告位 |
| VIP 金卡 | 可选（视觉占比大） | 静态金卡背景图 + 4 个静态宫格文案（用 `service` 组） | `mine_vip_card` |
| 广告 SDK / 开屏 / 插屏 / 悬浮广告 | **可省** | 删 `MineFloatAdLayout`、`MainDropPicLayout`、Peacock/穿山甲/GDT 相关 | `fragment_mine.xml:41-45`；`main_tab_layout.xml:12-16` |
| VIP 支付 / 收银台 / 续费 | **可省** | 入口保留，点击弹「演示」提示 | `SsyPayActivity` 等 |
| IM / 语音房 / 音频 Tab / AI 小鲤浮层 | **可省** | 直接不创建 `AudioPlayerTabView`、`cl_ai_xiaoli`、`cl_voice_room` | `main_tab_layout.xml:34-170`；`MainTabLayout.java:193-203` |
| 换肤 / 网络皮肤包 | **可省** | 固定白底 Tab 栏 | `MainTabLayout.java:310-330`、`:414-435` |
| 时光轴 / 提醒列表 | 可省（截图未展示） | 若省略，Header 之下的列表直接留空 | `MineFragment.java:363-381` |
| 一键登录 SDK | 可省 | 只留手机号/验证码占位 | `LoginTransActivity.java:259-286` |

---

## 7. 复刻要点

### 7.1 骨架选型建议

原实现 = 单 Activity（`MainActivity`）+ 1 个 `FrameLayout` 容器 + 4 个常驻 Fragment（show/hide）。

复刻建议（二选一，均能对齐视觉与交互）：

- **方案 A（贴近原实现）**：`MainActivity` + `FragmentContainerView` + 自绘 `BottomTabBar`（Compose 也可嵌）；4 个 Fragment 用 `add/show/hide`，保留 `onHiddenChanged` 式回调。
- **方案 B（Compose）**：`Scaffold(bottomBar = { MineTabBar(...) })` + `NavHost`，4 个 route；状态用 `rememberSaveable` 保存 selectedTab，避免重建丢失。

需要的页面清单（最小可复刻集）：

| # | 页面 | 说明 |
| --- | --- | --- |
| 1 | 日历 Tab | 月/周视图（本文范围外） |
| 2 | 黄历 Tab | 顶部「黄历 / 好运」MagicIndicator + ViewPager（`HuangLiFragment.java:104-122`，`res/values/arrays.xml:72-75`） |
| 3 | 天气 Tab | 城市页 ViewPager（`WeatherPageFragment`） |
| 4 | 我的 Tab | 本文重点 |
| 5 | 工具页 | 宫格「更多」的落点（`jumpToToolsTab`） |
| 6 | 登录页占位 | 手机号输入 + 演示登录 |
| 7 | 设置页 / 消息页 / 搜索页 | 三个图标入口（可先做空壳） |
| 8 | 会员页占位 | VIP 卡点击落点 |

### 7.2 设计 token（从资源中提取的实测值）

**颜色**（`res/values/colors.xml`）

| token | 值 | 用途 | 证据 |
| --- | --- | --- | --- |
| `themeRed`（`i0.B`） | **#D03D3D** (`rgb(208,61,61)`) | Tab 选中胶囊、我的页头部、圆角背景 | `src/common/i0.java:87` |
| `color_E0433B` | #e0433b | 「我的」自定义标题栏底色 | `res/values/colors.xml`；`fragment_mine.xml:15` |
| `color_f4f5f7` | #f4f5f7 | 页面底色 | `fragment_mine.xml:10` |
| `color_333333` / `color_222222` | #333333 / #222222 | 主文本 | 数据卡数字 / 宫格标题 |
| `color_666666` | #666666 | Tab 未选中文字 | `CalendarTabView.java:166` |
| `color_aaaaaa` | #aaaaaa | 次要说明文字（数据卡标签 14dp） | `layout_mine_header_view.xml:394` |
| `color_4E2A13` | #4e2a13 | VIP 卡文字（深棕） | `layout_mine_header_view.xml:277` |
| `white` / `white_15` / `white_20` / `white_70` / `white_80` | #ffffff / #26ffffff / #34ffffff / #b2ffffff / #ccffffff | 头部文字与半透明胶囊 | `colors.xml` |
| `color_e6e6e6` | #e6e6e6 | Tab 栏 1px 顶线 | `layout_main_tab.xml:13` |
| `color_FF5F57` | #ff5f57 | Tab 角标底 | `layout_main_tab_mine.xml:57` |

**圆角**

| 元素 | 值 | 证据 |
| --- | --- | --- |
| Tab 选中胶囊 | 15dp（`common_len_32px`） | `CalendarTabView.java:170` |
| 白卡（数据卡/工具卡） | 12dp（`shape_home_card_white_r12`） | `res/drawable/shape_home_card_white_r12.xml` |
| VIP 卡（CardView） | 12dp，`cardElevation=0` | `layout_mine_header_view.xml:254-255` |
| 头部底部圆角 | 30px ≈ 14.4dp（代码 `setViewBottomRoundBg(...,30.0f)`，单位 px） | `MineHeaderView.java:518`；`src/manager/UtilsManager.java:4899-4902` |
| 副标题胶囊 | `common_len_30px` = 14dp | `res/drawable/shape_mine_desc_bg.xml` |
| 「主页｜关注」胶囊 | `common_len_34px` = 16dp… 实际 `@dimen/common_len_34px` = 16dp（资源名 34px/2.0833） | `layout_mine_header_view.xml:202` |
| 消息角标 | 10.5dp（`dimen_10_5_dp`） | `layout_mine_header_view.xml:80` |
| 提醒「添加」胶囊 | 16dp | `:557` |

**字号（sp/dp 混用，原实现用 dp）**

| 用途 | 值 | 证据 |
| --- | --- | --- |
| Tab 文字 | 12dp | `layout_main_tab_calendar.xml:11` |
| 用户名 | 21dp（`common_text_size_44px`），bold | `layout_mine_header_view.xml:169-170` |
| 副标题 | 12dp（`common_text_size_26px`） | `:177` |
| 「主页/关注」 | 13dp（`common_text_size_28px`），bold | `:205-206` |
| 数据卡数字 | 22dp | `:384`；字体 `helper.d.e(ctx)` 自定义数字字体（`MineHeaderView.java:353-356`） |
| 数据卡标签 | 14dp，`#aaaaaa` | `:393` |
| VIP 标题 | 18dp bold | `:275-276` |
| VIP 四宫格 | 13dp | `:303` |
| 宫格标题（常用工具） | 18dp bold | `layout_mine_tools_list.xml:10-11` |
| 宫格单元文字 | 14dp，`#222222`@60% | `item_mine_fuc_view.xml:17-19` |
| 消息角标 | 12dp，`sans-serif-medium` | `layout_mine_header_view.xml:62`、`:76` |

**尺寸/间距**

| 项 | 值 | 证据 |
| --- | --- | --- |
| Tab 栏总高 | 60dp（白条 50dp + 顶部 10dp 透明） | `main_tab_layout.xml:30`；`layout_main_tab.xml:4`、`:9` |
| 内容区底部让位 | 50dp | `fragment_mine.xml:7` |
| 我的页头部高度 | 用户行 + `95dp` 占位（合计约 220dp+ 由约束推导，未在真机测量） | `layout_mine_header_view.xml:240-243` |
| 头像 | 120px = 56dp（外框 124px = 59.5dp） | `:98-99`、`:117-118` |
| 白卡高度 | 68dp | `:368` |
| VIP 卡上边距 | 141dp（`common_len_294px`） | `:249` |
| 数据卡相对 VIP 卡 | `marginTop=115dp` 约束在 VIP 卡顶（两卡存在叠压关系，按约束推导） | `:369-374` |
| 宫格图标 | 48dp | `item_mine_fuc_view.xml:13-14` |
| 宫格列数/间距 | 4 列 / 16dp 间隔 / 4dp 边距 | `MineToolRecyclerView.java:100-105` |
| 顶部功能图标内边距 | 8.5dp | `layout_mine_header_view.xml:27-33` |

**字体**：全局无自定义字体文件结论；仅数据卡数字使用 `cn.etouch.ecalendar.common.helper.d.e(ctx)`（`MineHeaderView.java:353-356`），**具体字体资源未确认**。

### 7.3 我的页组件拆分建议

| 组件 | 对应原 View | 备注 |
| --- | --- | --- |
| `MineTopBar` | `mine_top_fun_layout` | 搜索 / 消息(带角标) / 设置 |
| `UserRow` | `mine_top_user_layout` | 头像 + 昵称 + 副标题 + 主页关注胶囊 |
| `VipCard` | `mine_vip_card` | 香槟金渐变背景 webp（1065×480，`vip_img_card_mine_bg.webp`，右下半透「VIP」+ 暗纹）+ 标题 + 4 宫格 |
| `StatCard` | `mine_act_num_layout` | 3 数字 + 1 入口，白卡 12dp 圆角 |
| `BannerSlot` | `mine_banner_layout` | 宽高比 345:100 |
| `ToolGrid` | `MineToolRecyclerView` | 4 列，`item_mine_fuc_view` |
| `RemindCard` | `cl_ugc_num_view` | 可省略 |
| `BackToTop` | `mine_back_top_img` | 滚动超过 `i0.f5851w` 显示（`MineFragment.java:558-566`） |

---

## 8. 与截图对照

> 截图描述来自任务下达方；此处只做「元素 → 代码」映射，不评价截图本身。

| 截图可见元素 | 提供它的 View / 资源 / 字段 | 证据 |
| --- | --- | --- |
| 顶部红棕色头部 | `mine_header_top_layout`（背景运行时涂成 `i0.B` #D03D3D，底部圆角 30px）+ 右上装饰图 `me_img_wenli` | `layout_mine_header_view.xml:8-19`；`MineHeaderView.java:516-518`；`MineFragment.java:997-1024` |
| └ 是否为「渐变」 | **未确认**。代码只设置纯色 + `setTopBarTranslucent` 的 alpha 渐变；未找到头部渐变 drawable | 同上；`MineFragment.java:600-604` |
| 搜索图标 | `mine_search_img` ← `@drawable/mine_icon_search.webp`，点击 → `SearchActivity` | `layout_mine_header_view.xml:25-33`；`MineHeaderView.java:592-602` |
| 消息气泡 + 角标「60」 | `mine_msg_layout`（`ETADLayout` 内含 `ETIconButtonTextView buttonType=35`）+ `tvMessageUnreadCount`（白底、红字、1dp `color_E0433B` 描边、高 19dp、圆角 10.5dp）；数值来自 sp `messageCenterTotalCount` | `:46-83`；`MineHeaderView.java:386-393`、`:579-591` |
| 设置齿轮 | `mine_setting_txt` ← `@drawable/mine_icon_setting.webp`，点击 → `SettingActivity` | `:34-45`；`MineHeaderView.java:603-606` |
| 未登录头像（白圆底 + 灰色人像） | `mine_user_avatar_bg_view`(`shape_white_circle`) + `mine_user_avatar_default_img`(`message_head_single`，`shape_user_avatar_bg` 圆底) | `:96-121` |
| 「立即登录」 | `mine_user_name_txt`，未登录时 `text = @string/notice_loginNow`(「立即登录」)，21dp bold 白色 | `:168-175`；`MineHeaderView.java:691` |
| 「每天记得来打卡哦」 | `mine_user_desc_txt` ← 接口 `punch_remind`，12dp 白 80%，背景 `shape_mine_desc_bg`（白色 15% 胶囊，14dp 圆角） | `:176-188`；`MineHeaderView.java:655-662` |
| 右侧「主页｜关注」 | `mine_homepage_enter_txt`（白色 20% 胶囊，16dp 圆角）：`tvMineHomePage`(主页) + `vLineHomePage`(2px 白色 70% 分隔) + `tvAttentionHomePage`(关注)；整块一个点击 | `:190-238`；`MineHeaderView.java:569-578` |
| VIP 金卡（香槟金渐变） | `mine_vip_card` → `mine_vip_layout` ← `@drawable/vip_img_card_mine_bg.webp`（1065×480，金渐变 + 半透「VIP」+ 暗纹），CardView 12dp 圆角 | `:245-264` |
| └「尊享各类免费服务」标题 | `mine_vip_guide_title_txt`（18dp bold，`#4E2A13`，左侧 `me_vip_crown` 皇冠）← `VipRecBean.title`（服务端下发）或 `@string/vip_show_title` | `:274-291`；`MineHeaderView.java:700-735` |
| └「立即查看」按钮 | `mine_vip_open_img` ← `@drawable/mine_vip_open.png`（222×87px，图内文字「立即查看」）；VIP 有效换 `mine_vip_privilege` | `:265-273`；`MineHeaderView.java:699` |
| └ 四入口：提问咨询 / 国学视频 / 专属客服 / 数据恢复 | `vip_right_first_txt` / `_second_` / `_third_` / `_forth_`，13dp `#4E2A13`，`drawableTop`（24dp 高）；当 `VipRecBean.code == "service"` 时用这组文案 | `:302-357`；`MineHeaderView.java:722-727`；strings：`mine_vip_fortune_question/video`、`mine_vip_server`、`mine_vip_data` |
| 白卡三列：好运值 0 / 我的福币 0 / 我的提问 0 | `mine_act_num_layout`（白卡 12dp，68dp 高）；`mine_coin_num_txt`(好运值)、`mine_fu_coin_txt`(我的福币)、`mine_ask_num_txt`(我的提问)，数字 22dp `#333333`，标签 14dp `#aaaaaa` | `:361-463`；文案 `mine_fortune_coin_title` / `mine_fu_coin` / `mine_fortune_ask_title` |
| └ 迎锦鲤入口（鱼图标） | `mine_fortune_num_layout`：`ImageView(@drawable/mine_me_icon_yu, 32×31dp)` + `mine_fortune_content_txt`(「迎锦鲤」14dp)；点击 → `FortuneTaskActivity` | `:464-497`；`MineHeaderView.java:559-565`、`:636-638` |
| Banner「敲木鱼 清杂念 静心神」 | `mine_banner_layout` → `MineBannerView` → `WeBanner`（3000ms 自动轮播，345:100），素材来自广告位 `my_banner_868` | `:499-508`；`res/layout/layour_mine_banner_view.xml`；`src/a3/c.java:318-336` |
| 「常用工具」标题 + 8 宫格 | `mine_fuc_layout` → `MineToolRecyclerView`：标题 `tools_txt`「常用工具」（18dp bold）+ 右侧「更多」+ 4 列 Grid（`item_mine_fuc_view`：48dp 图标 + 14dp 标题） | `MineHeaderView.java:406-418`；`res/layout/layout_mine_tools_list.xml`；`res/layout/item_mine_fuc_view.xml` |
| └ 8 个工具（节日节气/日期计算/吉日查询/生理规律/历史年代/许愿花园/桌面插件/意见反馈） | 本地常量 `a3.c.k()`（有服务端配置则被覆盖） | `src/a3/c.java:337-383` |
| 底部 4 Tab（日历/黄历/天气/我的） | `MainTabLayout`（60dp）→ 4 个 `*TabView`（文字位图 105×57px，选中态白字 + #D03D3D 胶囊）；顺序 `{0 日历, 1 黄历, (8 音频 GONE), 2 天气, 4 我的}` | `res/layout/main_tab_layout.xml:27-33`；`MainTabLayout.java:41`、`:156-205`；`CalendarTabView.java:157-200` |

---

## 9. 未确认事项（明确标注）

1. 头部「红棕**渐变**」：代码中是**纯色** `#D03D3D`（+ 右上装饰 PNG + 滚动 alpha），未找到渐变 drawable；截图的渐变观感可能来自装饰图或系统状态栏叠加，**未确认**。
2. `setViewBottomRoundBg(view, 30.0f)` 的 `30.0f` 单位为 px（依据同类调用传 `dip2px(...)`），换算约 14.4dp；真机渲染值 **未确认**。
3. 每次切换都 `addToBackStack(null)` 且未见 `popBackStack`，返回键在 Tab 间的实际行为 **未确认**（`MainActivity` 未覆写 `onBackPressed`）。
4. `zhwnl://` 各 scheme 到具体 Activity 的一一映射 **未逐一确认**（统一分发在 `UtilsManager` 的 `startsWith` 长链里，如 `:1440-1450`）。
5. 登录页 6 个第三方槽位（`login_0..login_5`）实际对应哪些渠道、是否可关闭，**未确认**（受服务端开关控制）。
6. 数据卡数字字体（`helper.d.e()`）对应的字体资源文件 **未确认**。
7. 天气 Tab「切过来刷新」的具体网络刷新由内部 `WeatherFragment.handlePageShow` 触发，其内部实现不在本次范围，**未逐行确认**。
8. `mine_act_num_layout`（marginTop 115dp，约束在 VIP 卡顶部）与 VIP 卡（约 137dp 内容高）的**叠压视觉**为按约束推导，未在真机核对。
9. VIP 卡「尊享各类免费服务」具体文案来源：`VipRecBean.title` 由服务端下发（sp key 为 `m0.O1()`），下发内容 **未确认**。
10. 「我的」页 Gap：`fragment_mine.xml` 的 `mine_time_top_layout` 高 46dp + 状态栏 padding，与 Header 顶部（`mine_header_top_layout`）在滚动前后的遮挡关系，未在真机验证。
