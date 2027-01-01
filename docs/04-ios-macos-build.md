# iOS/macOS 构建说明（用户在 Mac 上执行）

## 前置
```bash
brew install xcodegen
```

## iOS
```bash
cd tripbook/ios && xcodegen generate
open TripBook.xcodeproj   # Xcode 里 Cmd+R 跑模拟器/真机
```

## macOS
```bash
cd tripbook/macos && xcodegen generate && open TripBook.xcodeproj
```

## 说明
- 共享业务代码在 `shared-swift/TripBookKit/`（Models + TripStore），两个 target 都直接引用源文件，不复制。
- 不需要手工建 pbxproj——project.yml 是声明式工程描述，XcodeGen 负责生成。
- 本机（Windows）无法编译 Swift；GitHub Actions 的 macos runner 可做 CI（后续加 `.github/workflows/swift.yml`）。
- 鸿蒙端待装 DevEco Studio 后同样方式补 `harmony/`。
