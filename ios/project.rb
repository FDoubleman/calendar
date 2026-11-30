require 'xcodeproj'
require 'fileutils'

FileUtils.rm_rf('WanNianLi.xcodeproj')
proj = Xcodeproj::Project.new('WanNianLi.xcodeproj')
proj.root_object.attributes['LastSwiftUpdateCheck'] = '2650'
proj.root_object.attributes['LastUpgradeCheck'] = '2650'

app = proj.new_target(:application, 'WanNianLi', :ios, '17.0')
tests = proj.new_target(:unit_test_bundle, 'WanNianLiTests', :ios, '17.0')
ui_tests = proj.new_target(:ui_test_bundle, 'WanNianLiUITests', :ios, '17.0')

# ---- 文件分组
app_group = proj.main_group.new_group('WanNianLi')
test_group = proj.main_group.new_group('WanNianLiTests')
ui_test_group = proj.main_group.new_group('WanNianLiUITests')

swift_files = Dir.glob('WanNianLi/**/*.swift').sort
swift_files.each do |path|
  ref = app_group.new_file(path)
  app.add_file_references([ref])
end

resource_files = Dir.glob('WanNianLi/Data/*').sort
resource_refs = resource_files.map { |path| app_group.new_file(path) }

# 反编译 APK 原始图标（由 scripts/import_apk_icons.py 生成；3x 图集 => pointSize = dp）
assets_ref = app_group.new_file('WanNianLi/Assets.xcassets')
assets_ref.last_known_file_type = 'folder.assetcatalog'
resource_refs << assets_ref

app.add_resources(resource_refs) unless resource_refs.empty?

Dir.glob('WanNianLiTests/**/*.swift').sort.each do |path|
  ref = test_group.new_file(path)
  tests.add_file_references([ref])
end

Dir.glob('WanNianLiUITests/**/*.swift').sort.each do |path|
  ref = ui_test_group.new_file(path)
  ui_tests.add_file_references([ref])
end

# ---- 构建配置
def base_settings(hash)
  hash.merge(
    'SWIFT_VERSION' => '5.0',
    'SDKROOT' => 'iphoneos',
    'SUPPORTED_PLATFORMS' => 'iphoneos iphonesimulator',
    'IPHONEOS_DEPLOYMENT_TARGET' => '17.0',
    'ENABLE_USER_SCRIPT_SANDBOXING' => 'NO',
    'SWIFT_STRICT_CONCURRENCY' => 'minimal',
    'DEVELOPMENT_TEAM' => '',
    'CODE_SIGNING_ALLOWED' => 'NO',
    'CODE_SIGN_IDENTITY' => ''
  )
end

# 真机签名（可选）：`DEVELOPMENT_TEAM=XXXXXXXXXX ruby project.rb`
# 不传时保持原行为（仅模拟器 / 无需签名）。
TEAM_ID = ENV['DEVELOPMENT_TEAM'].to_s
def device_signing(team_id)
  return {} if team_id.empty?
  {
    'CODE_SIGNING_ALLOWED' => 'YES',
    'CODE_SIGNING_REQUIRED' => 'YES',
    'CODE_SIGN_STYLE' => 'Automatic',
    'CODE_SIGN_IDENTITY' => 'Apple Development',
    'DEVELOPMENT_TEAM' => team_id
  }
end

app.build_configurations.each do |config|
  config.build_settings = base_settings({
    'PRODUCT_NAME' => 'WanNianLi',
    'PRODUCT_BUNDLE_IDENTIFIER' => ENV['BUNDLE_ID'] || 'app.wannianli.ios',
    'GENERATE_INFOPLIST_FILE' => 'YES',
    'INFOPLIST_KEY_UILaunchScreen_Generation' => 'YES',
    'INFOPLIST_KEY_CFBundleDisplayName' => '万年历',
    'INFOPLIST_KEY_UISupportedInterfaceOrientations' => 'UIInterfaceOrientationPortrait',
    'INFOPLIST_KEY_NSLocationWhenInUseUsageDescription' => '用于定位并获取当地天气',
    'ASSETCATALOG_COMPILER_APPICON_NAME' => '',
    'TARGETED_DEVICE_FAMILY' => '1,2',
    'MARKETING_VERSION' => '1.1.0',
    'CURRENT_PROJECT_VERSION' => '2',
  }).merge(device_signing(TEAM_ID))
end

tests.build_configurations.each do |config|
  config.build_settings = base_settings({
    'PRODUCT_NAME' => 'WanNianLiTests',
    'PRODUCT_BUNDLE_IDENTIFIER' => 'app.wannianli.ios.tests',
    'GENERATE_INFOPLIST_FILE' => 'YES',
    'TEST_HOST' => '$(BUILT_PRODUCTS_DIR)/WanNianLi.app/WanNianLi',
    'BUNDLE_LOADER' => '$(TEST_HOST)',
  })
end

tests.add_dependency(app)

ui_tests.build_configurations.each do |config|
  config.build_settings = base_settings({
    'PRODUCT_NAME' => 'WanNianLiUITests',
    'PRODUCT_BUNDLE_IDENTIFIER' => 'app.wannianli.ios.uitests',
    'GENERATE_INFOPLIST_FILE' => 'YES',
    'TEST_TARGET_NAME' => 'WanNianLi',
  })
end

ui_tests.add_dependency(app)

proj.save

# ---- Scheme（xcodebuild 需要 shared scheme）
scheme = Xcodeproj::XCScheme.new
scheme.add_build_target(app)
scheme.set_launch_target(app)
scheme.add_test_target(tests)
scheme.add_test_target(ui_tests)
scheme.save_as('WanNianLi.xcodeproj', 'WanNianLi', true)

puts "project generated: #{swift_files.size} swift files, #{resource_files.size} resources"
